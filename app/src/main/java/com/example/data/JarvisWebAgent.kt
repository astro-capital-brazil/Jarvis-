package com.example.data

import android.util.Log
import com.example.model.FetchedSourceContent
import com.example.model.ResearchBundle
import com.example.model.WebSearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "JarvisWebAgent"

class JarvisWebAgent(
    private val client: OkHttpClient = defaultClient(),
    private val supabaseAiClient: SupabaseAiClient? = null
) {

    @Volatile
    var lastSearchBrainsSummary: String = "Direct Web Search"
        private set

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        private val ACADEMIC_DOMAINS = listOf(
            ".edu", ".ac.", "arxiv.org", "scholar.google", "pubmed", "ncbi.nlm.nih.gov",
            "nature.com", "science.org", "sciencedirect.com", "springer.com", "ieee.org",
            "asme.org", "mit.edu", "stanford.edu", "nist.gov", "nasa.gov", "openstax.org",
            "khanacademy.org", "libretexts.org", "openalex.org", "doi.org", "researchgate.net"
        )

        private val OFFICIAL_REFERENCE_DOMAINS = listOf(
            ".gov", "who.int", "worldbank.org", "un.org", "wikipedia.org", "britannica.com",
            "developer.android.com", "kotlinlang.org", "docs.python.org", "iso.org", "mau.edu.ng"
        )

        private val REPUTABLE_NEWS_TECH_DOMAINS = listOf(
            "reuters.com", "apnews.com", "bbc.com", "bbc.co.uk", "aljazeera.com",
            "arstechnica.com", "techcrunch.com", "github.com", "stackoverflow.com",
            "engineeringtoolbox.com", "hyperphysics.phy-astr.gsu.edu"
        )

        fun extractDomain(rawUrl: String): String {
            return runCatching {
                val uri = URI(rawUrl)
                uri.host?.removePrefix("www.")?.lowercase(Locale.ROOT).orEmpty()
            }.getOrDefault("")
        }

        fun classifyAuthorityTier(domain: String): Pair<String, Int> {
            val d = domain.lowercase(Locale.ROOT)
            return when {
                d.isBlank() -> "General" to 1
                ACADEMIC_DOMAINS.any { d.contains(it) || d.endsWith(it) } -> "Academic / Scientific" to 4
                OFFICIAL_REFERENCE_DOMAINS.any { d.contains(it) || d.endsWith(it) } -> "Official / Reference" to 3
                REPUTABLE_NEWS_TECH_DOMAINS.any { d.contains(it) || d.endsWith(it) } -> "Reputable News / Tech" to 2
                else -> "General Web" to 1
            }
        }
    }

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

    suspend fun searchWeb(query: String, isAcademicFocus: Boolean = false): List<WebSearchResult> = withContext(Dispatchers.IO) {
        val (results, _, _) = searchWebWithBrains(query, isAcademicFocus)
        results
    }

    private suspend fun searchWebWithBrains(
        query: String,
        isAcademicFocus: Boolean
    ): Triple<List<WebSearchResult>, List<FetchedSourceContent>, List<String>> = coroutineScope {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@coroutineScope Triple(emptyList(), emptyList(), emptyList())
        val lower = cleanQuery.lowercase(Locale.ROOT)
        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        val errors = mutableListOf<String>()
        val isNewsQuery = lower.contains("news") || lower.contains("latest") || lower.contains("today")

        val tavilyJob = if (supabaseAiClient?.isConfigured() == true) {
            async(Dispatchers.IO) {
                runCatching { supabaseAiClient.requestTavilySearch(cleanQuery, deep = true, maxResults = 6) }.getOrNull()
            }
        } else null

        val serperJob = if (supabaseAiClient?.isConfigured() == true) {
            async(Dispatchers.IO) {
                runCatching { supabaseAiClient.requestSerperSearch(cleanQuery, isNews = isNewsQuery, num = 6) }.getOrDefault(emptyList())
            }
        } else null

        val ddgJob = async(Dispatchers.IO) {
            fetchDuckDuckGoResults(encoded, errors)
        }
        val wikiJob = async(Dispatchers.IO) {
            fetchWikipediaSearchResults(encoded, errors)
        }
        val openAlexJob = if (isAcademicFocus) {
            async(Dispatchers.IO) {
                fetchOpenAlexAcademicResults(encoded, errors)
            }
        } else {
            null
        }

        val tavilyOut = tavilyJob?.await()
        val serperOut = serperJob?.await().orEmpty()
        val ddgOut = ddgJob.await()
        val wikiOut = wikiJob.await()
        val openAlexOut = openAlexJob?.await().orEmpty()

        val usedBrains = mutableListOf<String>()
        if (tavilyOut != null && tavilyOut.searchResults.isNotEmpty()) usedBrains.add("Tavily")
        if (serperOut.isNotEmpty()) usedBrains.add("Serper")
        if (ddgOut.isNotEmpty()) usedBrains.add("DuckDuckGo")
        if (wikiOut.isNotEmpty()) usedBrains.add("Wikipedia")
        if (openAlexOut.isNotEmpty()) usedBrains.add("OpenAlex")

        val combined = mutableListOf<WebSearchResult>()
        tavilyOut?.searchResults?.let { combined.addAll(it) }
        combined.addAll(serperOut)
        combined.addAll(wikiOut)
        combined.addAll(openAlexOut)
        combined.addAll(ddgOut)

        val deduped = combined
            .filter { it.url.startsWith("http") && it.title.isNotBlank() }
            .distinctBy { normalizeUrl(it.url) }
            .sortedByDescending { classifyAuthorityTier(it.domain.ifBlank { extractDomain(it.url) }).second }
            .take(10)

        // Attempt Cohere semantic rerank over deduplicated search results when available
        val finalRanked = if (supabaseAiClient?.isConfigured() == true && deduped.size >= 2) {
            val docs = deduped.map { "${it.title}. ${it.snippet}" }
            val rerankedIndices = runCatching {
                supabaseAiClient.requestCohereRerank(cleanQuery, docs, topN = minOf(8, deduped.size))
            }.getOrNull()
            if (!rerankedIndices.isNullOrEmpty()) {
                usedBrains.add("Cohere Rerank")
                rerankedIndices.map { (idx, _) -> deduped[idx] }
            } else {
                deduped.take(8)
            }
        } else {
            deduped.take(8)
        }

        lastSearchBrainsSummary = if (usedBrains.isEmpty()) "Direct Web Fallback" else usedBrains.joinToString(" + ")

        val extractedFromTavily = tavilyOut?.extractedSources.orEmpty()
        Triple(finalRanked, extractedFromTavily, if (finalRanked.isNotEmpty()) emptyList() else errors.distinct())
    }

    private fun fetchDuckDuckGoResults(encodedQuery: String, errors: MutableList<String>): List<WebSearchResult> {
        val out = mutableListOf<WebSearchResult>()
        runCatching {
            val req = Request.Builder()
                .url("https://html.duckduckgo.com/html/?q=$encodedQuery")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    errors.add("Web search engine returned HTTP ${resp.code}")
                    return out
                }
                val html = resp.body?.string().orEmpty()
                val linkRegex = Regex(
                    "<a[^>]*class=\"[^\"]*result__a[^\"]*\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>",
                    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
                )
                val snippetRegex = Regex(
                    "<(?:a|div)[^>]*class=\"[^\"]*result__snippet[^\"]*\"[^>]*>(.*?)</(?:a|div)>",
                    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
                )
                val links = linkRegex.findAll(html).toList()
                val snippets = snippetRegex.findAll(html).toList()

                links.take(6).forEachIndexed { idx, match ->
                    val resolvedUrl = resolveDuckDuckGoRedirect(match.groupValues[1])
                    val title = stripHtml(match.groupValues[2])
                    val snippet = snippets.getOrNull(idx)?.let { stripHtml(it.groupValues[1]) }.orEmpty()
                    if (title.isNotBlank() && resolvedUrl.startsWith("http")) {
                        val domain = extractDomain(resolvedUrl)
                        val (tier, _) = classifyAuthorityTier(domain)
                        out.add(
                            WebSearchResult(
                                title = title,
                                url = resolvedUrl,
                                snippet = snippet,
                                domain = domain,
                                authorityTier = tier
                            )
                        )
                    }
                }
            }
        }.onFailure {
            Log.w(TAG, "DDG search failed", it)
            errors.add("Web search unreachable (${it.javaClass.simpleName})")
        }
        return out
    }

    private fun fetchWikipediaSearchResults(encodedQuery: String, errors: MutableList<String>): List<WebSearchResult> {
        val out = mutableListOf<WebSearchResult>()
        runCatching {
            val url = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encodedQuery&srlimit=3&utf8=1&format=json"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "JarvisAndroidAgent/1.0 (AcademicResearch)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    errors.add("Wikipedia index returned HTTP ${resp.code}")
                    return out
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val arr = json.optJSONObject("query")?.optJSONArray("search") ?: return out
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val snippet = stripHtml(obj.optString("snippet"))
                    val timestamp = obj.optString("timestamp").take(10)
                    if (title.isNotBlank()) {
                        val slug = URLEncoder.encode(title.replace(" ", "_"), "UTF-8")
                        out.add(
                            WebSearchResult(
                                title = "$title — Wikipedia",
                                url = "https://en.wikipedia.org/wiki/$slug",
                                snippet = snippet.take(400),
                                publishedDate = timestamp,
                                domain = "en.wikipedia.org",
                                authorityTier = "Official / Reference"
                            )
                        )
                    }
                }
            }
        }.onFailure {
            Log.w(TAG, "Wikipedia search failed", it)
            errors.add("Wikipedia lookup failed (${it.javaClass.simpleName})")
        }
        return out
    }

    private fun fetchOpenAlexAcademicResults(encodedQuery: String, errors: MutableList<String>): List<WebSearchResult> {
        val out = mutableListOf<WebSearchResult>()
        runCatching {
            val url = "https://api.openalex.org/works?search=$encodedQuery&per-page=3&select=id,title,publication_year,doi,primary_location"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "JarvisAndroidAgent/1.0 (AcademicResearch)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    errors.add("Academic paper index returned HTTP ${resp.code}")
                    return out
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val resultsArr = json.optJSONArray("results") ?: return out
                for (i in 0 until resultsArr.length()) {
                    val work = resultsArr.optJSONObject(i) ?: continue
                    val title = work.optString("title").trim()
                    val year = work.optInt("publication_year", 0)
                    val doi = work.optString("doi").trim()
                    val landingUrl = work.optJSONObject("primary_location")
                        ?.optString("landing_page_url")
                        ?.trim()
                        .orEmpty()
                    val openAlexId = work.optString("id").trim()
                    val bestUrl = landingUrl.ifBlank { doi }.ifBlank { openAlexId }
                    val sourceName = work.optJSONObject("primary_location")
                        ?.optJSONObject("source")
                        ?.optString("display_name")
                        ?.trim()
                        .orEmpty()

                    if (title.isNotBlank() && bestUrl.startsWith("http")) {
                        val domain = extractDomain(bestUrl)
                        val venuePart = if (sourceName.isNotBlank()) "Published in $sourceName. " else ""
                        val yearPart = if (year > 0) "Year: $year. " else ""
                        out.add(
                            WebSearchResult(
                                title = title,
                                url = bestUrl,
                                snippet = "${venuePart}${yearPart}Peer-reviewed / academic work indexed by OpenAlex.",
                                publishedDate = if (year > 0) year.toString() else "",
                                domain = domain.ifBlank { "openalex.org" },
                                authorityTier = "Academic / Scientific"
                            )
                        )
                    }
                }
            }
        }.onFailure {
            Log.w(TAG, "OpenAlex search failed", it)
            errors.add("Academic index unreachable (${it.javaClass.simpleName})")
        }
        return out
    }

    /**
     * Performs multi-source live internet research:
     * 1. Queries search engines (+ Wikipedia & OpenAlex for academic queries)
     * 2. Ranks and deduplicates authoritative sources across distinct domains
     * 3. Fetches readable article text & publication dates in parallel
     * 4. Records any failed/unavailable pages gracefully without fabricating URLs
     */
    suspend fun researchTopic(
        query: String,
        isAcademicFocus: Boolean = false
    ): ResearchBundle = withContext(Dispatchers.IO) {
        val (searchResults, preExtracted, searchErrors) = searchWebWithBrains(query, isAcademicFocus)
        val preExtractedByUrl = preExtracted.associateBy { normalizeUrl(it.url) }
        val candidates = selectDiverseAuthoritativeCandidates(searchResults, maxCount = 3)

        val fetchedSources = coroutineScope {
            candidates.map { candidate ->
                val cachedTavily = preExtractedByUrl[normalizeUrl(candidate.url)]
                if (cachedTavily != null && cachedTavily.excerpt.length >= 160) {
                    async { cachedTavily }
                } else {
                    async(Dispatchers.IO) {
                        fetchWebpageDetails(
                            rawUrl = candidate.url,
                            fallbackTitle = candidate.title,
                            fallbackDate = candidate.publishedDate,
                            authorityTier = candidate.authorityTier
                        )
                    }
                }
            }.awaitAll()
        }

        val mergedSources = (fetchedSources + preExtracted)
            .distinctBy { normalizeUrl(it.url) }
            .take(4)

        val unavailable = mergedSources
            .filter { !it.fetchSucceeded }
            .map { "${it.url} (${it.failureReason.ifBlank { "unavailable" }})" }

        ResearchBundle(
            query = query,
            searchResults = searchResults,
            fetchedSources = mergedSources,
            unavailableSources = unavailable,
            isAcademicFocus = isAcademicFocus,
            searchErrors = searchErrors
        )
    }

    /**
     * Backwards-compatible wrapper used by existing callers.
     */
    suspend fun deepResearch(query: String): Pair<List<WebSearchResult>, String> = withContext(Dispatchers.IO) {
        val bundle = researchTopic(query, isAcademicFocus = false)
        val compiled = bundle.fetchedSources
            .filter { it.fetchSucceeded && it.excerpt.isNotBlank() }
            .mapIndexed { idx, src ->
                val dateSuffix = if (src.publishedDate.isNotBlank()) " | Published: ${src.publishedDate}" else ""
                "--- SOURCE ${idx + 1} [${src.authorityTier}$dateSuffix]: ${src.title} (${src.url}) ---\n${src.excerpt.take(2600)}"
            }
            .joinToString("\n\n")
        bundle.searchResults to compiled
    }

    suspend fun fetchWebpageDetails(
        rawUrl: String,
        fallbackTitle: String = "",
        fallbackDate: String = "",
        authorityTier: String = ""
    ): FetchedSourceContent = withContext(Dispatchers.IO) {
        val url = if (rawUrl.startsWith("http")) rawUrl else "https://$rawUrl"
        val domain = extractDomain(url)
        val tier = authorityTier.ifBlank { classifyAuthorityTier(domain).first }

        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext FetchedSourceContent(
                        title = fallbackTitle.ifBlank { url },
                        url = url,
                        domain = domain,
                        publishedDate = fallbackDate,
                        authorityTier = tier,
                        excerpt = "",
                        fetchSucceeded = false,
                        failureReason = "HTTP ${resp.code}"
                    )
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                if (contentType.isNotBlank() && !contentType.contains("text") && !contentType.contains("json") && !contentType.contains("xml")) {
                    return@withContext FetchedSourceContent(
                        title = fallbackTitle.ifBlank { url },
                        url = url,
                        domain = domain,
                        publishedDate = fallbackDate,
                        authorityTier = tier,
                        excerpt = "",
                        fetchSucceeded = false,
                        failureReason = "Non-text content ($contentType)"
                    )
                }

                val html = resp.body?.string().orEmpty()
                val titleMatch = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(html)
                val title = titleMatch?.let { stripHtml(it.groupValues[1]) }?.takeIf { it.isNotBlank() }
                    ?: fallbackTitle.ifBlank { url }
                val pubDate = extractPublicationDate(html).ifBlank { fallbackDate }
                val cleaned = extractReadableText(html).take(4500)

                if (cleaned.length < 40) {
                    FetchedSourceContent(
                        title = title,
                        url = url,
                        domain = domain,
                        publishedDate = pubDate,
                        authorityTier = tier,
                        excerpt = "",
                        fetchSucceeded = false,
                        failureReason = "Page returned minimal readable text (possibly JS-gated)"
                    )
                } else {
                    FetchedSourceContent(
                        title = title,
                        url = url,
                        domain = domain,
                        publishedDate = pubDate,
                        authorityTier = tier,
                        excerpt = cleaned,
                        fetchSucceeded = true
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Webpage fetch failed for $url", e)
            FetchedSourceContent(
                title = fallbackTitle.ifBlank { url },
                url = url,
                domain = domain,
                publishedDate = fallbackDate,
                authorityTier = tier,
                excerpt = "",
                fetchSucceeded = false,
                failureReason = e.javaClass.simpleName
            )
        }
    }

    suspend fun fetchWebpageText(rawUrl: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val details = fetchWebpageDetails(rawUrl)
        details.title to details.excerpt
    }

    private fun selectDiverseAuthoritativeCandidates(
        results: List<WebSearchResult>,
        maxCount: Int
    ): List<WebSearchResult> {
        val eligible = results.filter { res ->
            val u = res.url.lowercase(Locale.ROOT)
            !u.contains("youtube.com") && !u.contains("youtu.be") &&
                !u.contains("google.com/search") && !u.endsWith(".pdf")
        }
        val chosen = mutableListOf<WebSearchResult>()
        val usedDomains = mutableSetOf<String>()
        for (item in eligible) {
            val dom = item.domain.ifBlank { extractDomain(item.url) }
            if (dom !in usedDomains) {
                chosen.add(item)
                usedDomains.add(dom)
                if (chosen.size >= maxCount) return chosen
            }
        }
        for (item in eligible) {
            if (chosen.none { it.url == item.url }) {
                chosen.add(item)
                if (chosen.size >= maxCount) break
            }
        }
        return chosen
    }

    private fun extractPublicationDate(html: String): String {
        val patterns = listOf(
            Regex("""<meta[^>]+property=["']article:published_time["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+property=["']article:published_time["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+name=["'](?:pubdate|publishdate|date|dc\.date\.issued|citation_publication_date)["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex(""""datePublished"\s*:\s*"([^"]+)""""),
            Regex("""<time[^>]+datetime=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        )
        for (pattern in patterns) {
            val raw = pattern.find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val normalized = Regex("""\d{4}-\d{2}-\d{2}|\d{4}""").find(raw)?.value.orEmpty()
            if (normalized.isNotBlank()) return normalized
        }
        return ""
    }

    private fun extractReadableText(html: String): String {
        val stripped = html
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<noscript[^>]*>.*?</noscript>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<nav[^>]*>.*?</nav>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<footer[^>]*>.*?</footer>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<aside[^>]*>.*?</aside>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<svg[^>]*>.*?</svg>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
        return stripHtml(stripped)
    }

    private fun normalizeUrl(url: String): String {
        return url.trim().trimEnd('/').lowercase(Locale.ROOT)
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
