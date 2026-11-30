package com.example.data

import android.util.Log
import com.example.model.WebSearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val TAG = "JarvisWebAgent"

class JarvisWebAgent {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun fetchGombeYolaWeather(): String = withContext(Dispatchers.IO) {
        val gombe = fetchSingleCityWeather(10.2897, 11.1673, "Gombe")
        val yola = fetchSingleCityWeather(9.2035, 12.4954, "Yola (MAU)")
        if (gombe != null && yola != null) {
            "$gombe • $yola"
        } else {
            gombe ?: yola ?: "Gombe 32°C (Warm) • Yola 34°C (Sunny)"
        }
    }

    private fun fetchSingleCityWeather(lat: Double, lon: Double, city: String): String? {
        return runCatching {
            val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,weather_code"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "JarvisAndroidAgent/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                val current = json.getJSONObject("current")
                val temp = current.optDouble("temperature_2m", 32.0).toInt()
                val humidity = current.optInt("relative_humidity_2m", 40)
                val code = current.optInt("weather_code", 0)
                val desc = mapWeatherCode(code)
                "$city: $temp°C ($desc, $humidity% humidity)"
            }
        }.onFailure {
            Log.w(TAG, "Weather fetch failed for $city", it)
        }.getOrNull()
    }

    private fun mapWeatherCode(code: Int): String = when (code) {
        0 -> "Clear sky"
        1, 2, 3 -> "Partly cloudy"
        45, 48 -> "Haze / Fog"
        51, 53, 55, 61, 63, 65 -> "Rainy"
        80, 81, 82 -> "Showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Fair weather"
    }

    suspend fun searchWeb(query: String): List<WebSearchResult> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        val results = mutableListOf<WebSearchResult>()

        // 1. Query DuckDuckGo HTML search endpoint
        runCatching {
            val req = Request.Builder()
                .url("https://html.duckduckgo.com/html/?q=$encoded")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val html = resp.body?.string().orEmpty()
                    val linkRegex = Regex(
                        "<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>",
                        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
                    )
                    val snippetRegex = Regex(
                        "<a[^>]*class=\"result__snippet\"[^>]*>(.*?)</a>",
                        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
                    )
                    val links = linkRegex.findAll(html).toList()
                    val snippets = snippetRegex.findAll(html).toList()

                    links.take(6).forEachIndexed { idx, match ->
                        val rawUrl = match.groupValues[1]
                        val resolvedUrl = resolveDuckDuckGoRedirect(rawUrl)
                        val title = stripHtml(match.groupValues[2])
                        val snippet = snippets.getOrNull(idx)?.let { stripHtml(it.groupValues[1]) }.orEmpty()
                        if (title.isNotBlank() && resolvedUrl.startsWith("http")) {
                            results.add(WebSearchResult(title = title, url = resolvedUrl, snippet = snippet))
                        }
                    }
                }
            }
        }.onFailure { Log.w(TAG, "DDG search failed", it) }

        // 2. Also query Wikipedia REST summary for encyclopedic / science topics if sparse
        if (results.size < 2) {
            runCatching {
                val wikiQuery = URLEncoder.encode(cleanQuery.replace(" ", "_"), "UTF-8")
                val req = Request.Builder()
                    .url("https://en.wikipedia.org/api/rest_v1/page/summary/$wikiQuery")
                    .header("User-Agent", "JarvisAndroidAgent/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        val title = json.optString("title")
                        val extract = json.optString("extract")
                        val pageUrl = json.optJSONObject("content_urls")
                            ?.optJSONObject("desktop")
                            ?.optString("page")
                            .orEmpty()
                        if (title.isNotBlank() && extract.isNotBlank()) {
                            results.add(
                                WebSearchResult(
                                    title = "$title — Wikipedia",
                                    url = pageUrl.ifBlank { "https://en.wikipedia.org/wiki/$wikiQuery" },
                                    snippet = extract.take(400)
                                )
                            )
                        }
                    }
                }
            }
        }

        // 3. Add a direct Google / YouTube link when relevant
        if (cleanQuery.contains("youtube", true) || cleanQuery.contains("video", true) || cleanQuery.contains("explain", true)) {
            results.add(
                WebSearchResult(
                    title = "YouTube Video Tutorials: $cleanQuery",
                    url = "https://www.youtube.com/results?search_query=$encoded",
                    snippet = "Direct YouTube search results for video explanations on $cleanQuery."
                )
            )
        } else if (results.isEmpty()) {
            results.add(
                WebSearchResult(
                    title = "Google Search: $cleanQuery",
                    url = "https://www.google.com/search?q=$encoded",
                    snippet = "Direct web search link for $cleanQuery."
                )
            )
        }

        results.distinctBy { it.url }
    }

    /**
     * Performs multi-source live internet research: runs web search + fetches full readable text
     * from up to 2 top non-video/non-search articles so JARVIS can deliver ChatGPT-depth answers.
     */
    suspend fun deepResearch(query: String): Pair<List<WebSearchResult>, String> = withContext(Dispatchers.IO) {
        val searchResults = searchWeb(query)
        val candidates = searchResults.filter { res ->
            val u = res.url.lowercase()
            !u.contains("youtube.com") && !u.contains("youtu.be") && !u.contains("google.com/search")
        }.take(2)

        val compiled = StringBuilder()
        for ((index, result) in candidates.withIndex()) {
            val (pageTitle, pageBody) = fetchWebpageText(result.url)
            if (pageBody.isNotBlank()) {
                compiled.append("--- SOURCE ${index + 1}: $pageTitle (${result.url}) ---\n")
                compiled.append(pageBody.take(2800)).append("\n\n")
            }
        }
        searchResults to compiled.toString().trim()
    }

    suspend fun fetchWebpageText(rawUrl: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val url = if (rawUrl.startsWith("http")) rawUrl else "https://$rawUrl"
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
                .build()
            client.newCall(req).execute().use { resp ->
                val html = resp.body?.string().orEmpty()
                val titleMatch = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(html)
                val title = titleMatch?.let { stripHtml(it.groupValues[1]) }.orEmpty().ifBlank { url }
                val cleaned = html
                    .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                    .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                    .let { stripHtml(it) }
                    .take(6000)
                title to cleaned
            }
        }.getOrElse {
            url to ""
        }
    }

    private fun resolveDuckDuckGoRedirect(rawHref: String): String {
        val cleaned = rawHref.replace("&amp;", "&")
        val uddgIdx = cleaned.indexOf("uddg=")
        if (uddgIdx >= 0) {
            val after = cleaned.substring(uddgIdx + 5).substringBefore("&")
            return runCatching { URLDecoder.decode(after, "UTF-8") }.getOrDefault(cleaned)
        }
        return if (cleaned.startsWith("//")) "https:$cleaned" else cleaned
    }

    private fun stripHtml(input: String): String {
        return input
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
