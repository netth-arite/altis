package com.altis.domain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URI
import java.net.URLEncoder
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
        .followSslRedirects(true)
        .build()

    private val urlRegex = Regex("""https?://[^\s<>"]+""")
    private val youtubeIdRegex = Regex(
        """(?:youtube\.com/(?:watch\?v=|shorts/|embed/)|youtu\.be/)([A-Za-z0-9_-]{11})"""
    )
    private val igShortcodeRegex = Regex("""/(?:reel|reels|p|tv)/([A-Za-z0-9_-]+)""")
    private val instagramHandleRegex = Regex("""\(@([A-Za-z0-9._]+)\)""")
    private val instagramOnTitleRegex = Regex("""^([A-Za-z0-9._\s]+?)\s+on\s+Instagram""", RegexOption.IGNORE_CASE)
    private val igLikesWrapperRegex = Regex(
        """^.*?-\s*([A-Za-z0-9._]+)\s+on\s+[^:]+:\s*["“](.*)["”]\.?\s*$""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )
    private val igColonQuoteWrapperRegex = Regex(
        """^[^"\n]{1,120}:\s*["“](.*)["”]\.?\s*$""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    private val crawlerUserAgents = listOf(
        "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)",
        "WhatsApp/2.24.24.78",
        "Twitterbot/1.0"
    )

    private const val BROWSER_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    suspend fun extractCaptionOrText(input: String): Result<String> {
        return extractCaptionWithMetadata(input).map { it.caption }
    }

    suspend fun extractCaptionWithMetadata(input: String): Result<FetchedCaption> =
        withContext(Dispatchers.IO) {
            val trimmed = input.trim()
            if (trimmed.isBlank()) {
                return@withContext Result.failure(
                    IllegalArgumentException("Paste a recipe link or caption first.")
                )
            }

            val rawUrl = urlRegex.find(trimmed)?.value?.trimEnd('.', ',', ')', ']')
            if (rawUrl == null) {
                return@withContext Result.success(FetchedCaption(caption = trimmed))
            }

            if (isInstagramUrl(rawUrl)) {
                return@withContext fetchInstagramReelOrPost(rawUrl)
            }

            fetchGenericWebOrYouTube(rawUrl)
        }

    private fun isInstagramUrl(url: String): Boolean {
        val host = runCatching { URI(url).host?.lowercase().orEmpty() }.getOrDefault("")
        return host.contains("instagram.com") || host.contains("instagr.am")
    }

    private fun fetchInstagramReelOrPost(rawUrl: String): Result<FetchedCaption> {
        val resolvedUrl = resolveInstagramRedirectIfNeeded(rawUrl)
        val shortcode = igShortcodeRegex.find(resolvedUrl)?.groupValues?.getOrNull(1)
            ?: igShortcodeRegex.find(rawUrl)?.groupValues?.getOrNull(1)

        var fallbackImage: String? = null
        var fallbackHandle: String? = null

        if (shortcode != null) {
            fetchFromInstagramEmbed(shortcode)?.let { embed ->
                if (embed.caption.isNotBlank()) return Result.success(embed)
                fallbackImage = fallbackImage ?: embed.imageUrl
                fallbackHandle = fallbackHandle ?: embed.sourceHandle
            }
        }

        val canonicalUrls = buildList {
            if (shortcode != null) {
                add("https://www.instagram.com/reel/$shortcode/")
                add("https://www.instagram.com/p/$shortcode/")
            } else {
                add(resolvedUrl)
            }
        }

        for (targetUrl in canonicalUrls) {
            for (ua in crawlerUserAgents) {
                val fetched = fetchInstagramMetaWithUa(targetUrl, ua)
                if (fetched != null) {
                    if (fetched.caption.isNotBlank()) {
                        return Result.success(
                            fetched.copy(
                                imageUrl = fetched.imageUrl ?: fallbackImage,
                                sourceHandle = fetched.sourceHandle ?: fallbackHandle
                            )
                        )
                    }
                    fallbackImage = fallbackImage ?: fetched.imageUrl
                    fallbackHandle = fallbackHandle ?: fetched.sourceHandle
                }
            }
        }

        if (shortcode != null) {
            fetchFromInstagramGraphQl(shortcode)?.let { gql ->
                if (gql.caption.isNotBlank()) {
                    return Result.success(
                        gql.copy(
                            imageUrl = gql.imageUrl ?: fallbackImage,
                            sourceHandle = gql.sourceHandle ?: fallbackHandle
                        )
                    )
                }
            }
        }

        return Result.failure(
            IllegalStateException(
                "Instagram didn't expose a caption for this Reel (it may be private, captionless, or temporarily rate-limited). Copy the caption text from Instagram and paste it here."
            )
        )
    }

    private fun resolveInstagramRedirectIfNeeded(url: String): String {
        if (igShortcodeRegex.containsMatchIn(url)) return url
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", crawlerUserAgents.first())
                .build()
            client.newCall(req).execute().use { resp ->
                resp.request.url.toString()
            }
        }.getOrDefault(url)
    }

    private fun fetchFromInstagramEmbed(shortcode: String): FetchedCaption? {
        val embedUrl = "https://www.instagram.com/p/$shortcode/embed/captioned/"
        val html = runCatching {
            val req = Request.Builder()
                .url(embedUrl)
                .header("User-Agent", BROWSER_UA)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Sec-Fetch-Mode", "navigate")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body?.string()
            }
        }.getOrNull() ?: return null

        val doc = Jsoup.parse(html, embedUrl)
        doc.outputSettings(Document.OutputSettings().prettyPrint(false))

        val domHandle = doc.selectFirst(".UsernameText, a.Username, .CaptionUsername")
            ?.text()
            ?.trim()
            ?.removePrefix("@")
            ?.takeIf { it.isNotBlank() }

        val domImage = doc.selectFirst("img.EmbeddedMediaImage, .EmbeddedMedia img, img[src*=cdninstagram]")
            ?.attr("src")
            ?.takeIf { it.startsWith("http") }

        val domCaption = doc.selectFirst(".Caption")?.clone()?.let { capEl ->
            capEl.select(".CaptionUsername, .CaptionComments, .CaptionComment").remove()
            capEl.select("br").after("\\n")
            capEl.text()
                .replace("\\n", "\n")
                .replace(Regex("""\n{3,}"""), "\n\n")
                .trim()
        }?.takeIf { it.isNotBlank() && !isInstagramBoilerplate(it) }

        val jsonCaption = extractCaptionFromEmbedScripts(html)
        val jsonImage = extractJsonStringField(html, "display_url")
            ?: extractJsonStringField(html, "thumbnail_src")
        val jsonHandle = extractJsonStringField(html, "username")

        val bestCaption = listOfNotNull(jsonCaption, domCaption)
            .filter { it.isNotBlank() && !isInstagramBoilerplate(it) }
            .maxByOrNull { it.length }
            .orEmpty()

        return FetchedCaption(
            caption = bestCaption,
            imageUrl = domImage ?: jsonImage,
            sourceHandle = domHandle ?: jsonHandle
        )
    }

    private fun extractCaptionFromEmbedScripts(html: String): String? {
        val candidates = mutableListOf<String>()

        val directIdx = html.indexOf("\"edge_media_to_caption\"")
        if (directIdx != -1) {
            val slice = html.substring(directIdx, (directIdx + 12000).coerceAtMost(html.length))
            extractJsonStringField(slice, "text")?.let { candidates += it }
        }

        val escapedIdx = html.indexOf("\\\"edge_media_to_caption\\\"")
        if (escapedIdx != -1) {
            val slice = html.substring(escapedIdx, (escapedIdx + 16000).coerceAtMost(html.length))
            val unescaped = unescapeOnce(slice)
            extractJsonStringField(unescaped, "text")?.let { candidates += it }
        }

        return candidates
            .map { it.trim() }
            .filter { it.isNotBlank() && !isInstagramBoilerplate(it) }
            .maxByOrNull { it.length }
    }

    private fun extractJsonStringField(text: String, fieldName: String): String? {
        val regex = Regex(""""$fieldName"\s*:\s*"((?:\\.|[^"\\])*)"""")
        val rawEscaped = regex.find(text)?.groupValues?.getOrNull(1) ?: return null
        return runCatching {
            JSONObject("""{"v":"$rawEscaped"}""").getString("v")
        }.getOrNull()
    }

    private fun unescapeOnce(input: String): String {
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (c == '\\' && i + 1 < input.length) {
                val next = input[i + 1]
                when (next) {
                    '"', '\\', '/' -> {
                        sb.append(next)
                        i += 2
                        continue
                    }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun fetchInstagramMetaWithUa(url: String, userAgent: String): FetchedCaption? {
        val html = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body?.string()
            }
        }.getOrNull() ?: return null

        val doc = Jsoup.parse(html, url)

        val ogTitle = doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
        val ogDesc = doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()
        val metaDesc = doc.selectFirst("meta[name=description]")?.attr("content")?.trim()
        val twitterDesc = doc.selectFirst("meta[name=twitter:description]")?.attr("content")?.trim()
        val ogImage = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()
            ?.takeIf { it.startsWith("http") }
        val twitterImage = doc.selectFirst("meta[name=twitter:image]")?.attr("content")?.trim()
            ?.takeIf { it.startsWith("http") }
        val ldCaption = extractLdJsonCaption(doc)

        var handle = extractHandle(url, ogTitle, ogDesc ?: metaDesc)
        val cleanedCandidates = listOfNotNull(ldCaption, ogDesc, metaDesc, twitterDesc, ogTitle)
            .map { raw ->
                val likesMatch = igLikesWrapperRegex.find(raw)
                if (likesMatch != null) {
                    if (handle.isNullOrBlank()) {
                        handle = likesMatch.groupValues[1].trim()
                    }
                    likesMatch.groupValues[2].trim()
                } else {
                    cleanInstagramWrapper(raw)
                }
            }
            .filter { it.isNotBlank() && !isInstagramBoilerplate(it) }

        val bestCaption = cleanedCandidates.maxByOrNull { it.length }.orEmpty()

        return FetchedCaption(
            caption = bestCaption,
            imageUrl = ogImage ?: twitterImage,
            sourceHandle = handle
        )
    }

    private fun fetchFromInstagramGraphQl(shortcode: String): FetchedCaption? {
        return runCatching {
            val variables = URLEncoder.encode("""{"shortcode":"$shortcode"}""", "UTF-8")
            val gqlUrl =
                "https://www.instagram.com/graphql/query/?query_hash=b3055c01b4b222b8a47dc12b090e4e64&variables=$variables"
            val req = Request.Builder()
                .url(gqlUrl)
                .header("User-Agent", BROWSER_UA)
                .header("x-ig-app-id", "936619743392459")
                .header("Accept", "*/*")
                .build()

            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body?.string()
            } ?: return@runCatching null

            if (!body.trimStart().startsWith("{")) return@runCatching null
            val media = JSONObject(body)
                .optJSONObject("data")
                ?.optJSONObject("shortcode_media")
                ?: return@runCatching null

            val captionText = media
                .optJSONObject("edge_media_to_caption")
                ?.optJSONArray("edges")
                ?.optJSONObject(0)
                ?.optJSONObject("node")
                ?.optString("text", "")
                ?.trim()
                .orEmpty()

            val imageUrl = media.optString("display_url", "").ifBlank { null }
            val username = media.optJSONObject("owner")?.optString("username", "")?.ifBlank { null }

            FetchedCaption(
                caption = captionText,
                imageUrl = imageUrl,
                sourceHandle = username
            )
        }.getOrNull()
    }

    private fun fetchGenericWebOrYouTube(url: String): Result<FetchedCaption> = runCatching {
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
        val ldRecipe = extractLdJsonCaption(doc)

        val ytId = youtubeIdRegex.find(url)?.groupValues?.getOrNull(1)
        val resolvedImage = ogImage
            ?: twitterImage
            ?: ytId?.let { "https://img.youtube.com/vi/$it/hqdefault.jpg" }

        val handle = extractHandle(url, ogTitle, ogDesc)

        val candidates = listOfNotNull(ldRecipe, ogDesc, twitterDesc, metaDesc, ogTitle)
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val bestCaption = candidates.maxByOrNull { it.length }
            ?: error("No readable recipe caption found at that link. Copy the caption text and paste it here.")

        val finalText = if (!ogTitle.isNullOrBlank() &&
            !bestCaption.contains(ogTitle.take(20), ignoreCase = true)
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

    private fun extractLdJsonCaption(doc: Document): String? {
        val scripts = doc.select("script[type=application/ld+json]")
        for (script in scripts) {
            val raw = script.data().trim()
            if (raw.isBlank()) continue
            val extracted = runCatching {
                val obj = if (raw.startsWith("[")) {
                    JSONArray(raw).optJSONObject(0)
                } else {
                    JSONObject(raw)
                } ?: return@runCatching null

                val body = obj.optString("articleBody").ifBlank {
                    obj.optString("caption").ifBlank { obj.optString("description") }
                }
                body.takeIf { it.isNotBlank() && !isInstagramBoilerplate(it) }
            }.getOrNull()
            if (!extracted.isNullOrBlank()) return extracted
        }
        return null
    }

    private fun isInstagramBoilerplate(text: String): Boolean {
        val lower = text.trim().lowercase()
        return lower.length < 8 ||
            lower == "instagram" ||
            lower.startsWith("create an account or log in to instagram") ||
            lower.startsWith("welcome back to instagram") ||
            lower.startsWith("log in to instagram") ||
            lower.startsWith("see instagram photos and videos")
    }

    private fun extractHandle(url: String, ogTitle: String?, ogDesc: String?): String? {
        val combined = listOfNotNull(ogTitle, ogDesc).joinToString(" ")
        instagramHandleRegex.find(combined)?.groupValues?.getOrNull(1)?.let { return it }
        ogTitle?.let { title ->
            instagramOnTitleRegex.find(title)?.groupValues?.getOrNull(1)?.trim()?.let {
                if (it.isNotBlank() && it.length <= 32) return it
            }
        }
        val host = runCatching { URI(url).host?.removePrefix("www.") }.getOrNull()
        return host?.takeIf { it.isNotBlank() }
    }

    private fun cleanInstagramWrapper(raw: String): String {
        val trimmed = raw.trim()
        val match = igColonQuoteWrapperRegex.find(trimmed)
        return if (match != null) {
            match.groupValues[1].trim()
        } else {
            trimmed
        }
    }
}