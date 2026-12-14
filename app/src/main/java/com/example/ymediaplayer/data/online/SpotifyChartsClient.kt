package com.example.ymediaplayer.data.online

import com.example.ymediaplayer.data.MusicItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ChartTrackSeed(
    val rank: Int,
    val title: String,
    val artist: String
)

data class PagedChartResult(
    val tracks: List<MusicItem>,
    val nextOffset: Int,
    val hasMoreSeeds: Boolean,
    val chartRanks: Map<String, Int> = emptyMap()
)

/**
 * Fetches live real-world Daily & Weekly music charts (no auth / API key required):
 * 1. Primary: Spotify Daily & Weekly Charts via Kworb (`kworb.net/spotify/country/{cc}_{daily|weekly}.html`)
 * 2. Fallback (Global): Official Spotify Charts public JSON (`charts-spotify-com-service.spotify.com/public/v0/charts`)
 * 3. Fallback (Regional): Official Apple Music RSS JSON (`rss.marketingtools.apple.com/api/v2/{cc}/music/most-played/{limit}/songs.json`)
 *
 * Matched tracks are resolved in parallel onto the active streaming catalog (JioSaavn or YouTube Music)
 * while strictly preserving the real chart rank order.
 */
object SpotifyChartsClient {

    private const val CHART_CACHE_TTL_MS = 30 * 60 * 1000L // 30 minutes
    private val chartSeedCache = ConcurrentHashMap<String, Pair<Long, List<ChartTrackSeed>>>()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val httpClient = OkHttpClient.Builder()
        .cache(null)
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    private val KWORB_ROW_REGEX = Regex(
        """<td\s+class="text\s+mp"[^>]*>\s*<div>\s*<a[^>]*>([^<]+)</a>\s*-\s*<a[^>]*>([^<]+)</a>""",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s]")
    private val PAREN_DECORATION_REGEX = Regex("\\((?:From|feat\\.|ft\\.|with|w/)[^)]*\\)|\\[[^]]*]", RegexOption.IGNORE_CASE)
    private val REMIX_OR_ALTERNATE_REGEX = Regex("\\b(slowed|reverb|lofi|lo-fi|8d|instrumental|karaoke|cover|ringtone|remix|mashup|sped up)\\b", RegexOption.IGNORE_CASE)

    internal fun kworbCountryCode(country: OnlineCountry): String = when (country) {
        OnlineCountry.INDIA -> "in"
        OnlineCountry.GLOBAL -> "global"
        OnlineCountry.IRAN -> "ir"
        OnlineCountry.INDONESIA -> "id"
        OnlineCountry.USA -> "us"
        OnlineCountry.UK -> "gb"
        OnlineCountry.CANADA -> "ca"
        OnlineCountry.AUSTRALIA -> "au"
        OnlineCountry.UAE -> "ae"
        OnlineCountry.SOUTH_KOREA -> "kr"
        OnlineCountry.JAPAN -> "jp"
        OnlineCountry.GERMANY -> "de"
        OnlineCountry.FRANCE -> "fr"
        OnlineCountry.BRAZIL -> "br"
    }

    internal fun appleCountryCode(country: OnlineCountry): String = when (country) {
        OnlineCountry.GLOBAL -> "us"
        else -> country.code.lowercase()
    }

    internal fun parseKworbChartHtml(html: String, limit: Int): List<ChartTrackSeed> {
        if (html.isBlank()) return emptyList()
        val seeds = mutableListOf<ChartTrackSeed>()
        var rank = 1
        for (match in KWORB_ROW_REGEX.findAll(html)) {
            val rawArtist = decodeHtmlEntities(match.groupValues[1]).trim()
            val rawTitle = decodeHtmlEntities(match.groupValues[2]).trim()
            if (rawArtist.isNotBlank() && rawTitle.isNotBlank()) {
                seeds.add(ChartTrackSeed(rank = rank++, title = rawTitle, artist = rawArtist))
                if (seeds.size >= limit) break
            }
        }
        return seeds
    }

    internal fun parseSpotifyPublicGlobalJson(rawJson: String, limit: Int): List<ChartTrackSeed> {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val views = root["chartEntryViewResponses"]?.jsonArray ?: return emptyList()
            val topTracksView = views.firstOrNull { view ->
                val chartType = view.jsonObject["displayChart"]
                    ?.jsonObject?.get("chartMetadata")
                    ?.jsonObject?.get("dimensions")
                    ?.jsonObject?.get("chartType")
                    ?.jsonPrimitive?.content
                chartType == "TOP_TRACK"
            }?.jsonObject ?: views.firstOrNull()?.jsonObject ?: return emptyList()

            val entries = topTracksView["entries"]?.jsonArray ?: return emptyList()
            val seeds = mutableListOf<ChartTrackSeed>()
            for ((idx, elem) in entries.withIndex()) {
                val obj = elem.jsonObject
                val rank = obj["chartEntryData"]?.jsonObject?.get("currentRank")?.jsonPrimitive?.content?.toIntOrNull()
                    ?: (idx + 1)
                val meta = obj["trackMetadata"]?.jsonObject ?: continue
                val title = meta["trackName"]?.jsonPrimitive?.content?.trim().orEmpty()
                val artists = meta["artists"]?.jsonArray
                    ?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.content?.trim() }
                    ?.filter { it.isNotBlank() }
                    ?.joinToString(", ")
                    .orEmpty()
                if (title.isNotBlank() && artists.isNotBlank()) {
                    seeds.add(ChartTrackSeed(rank = rank, title = title, artist = artists))
                    if (seeds.size >= limit) break
                }
            }
            seeds
        }.getOrDefault(emptyList())
    }

    internal fun parseAppleMusicRssJson(rawJson: String, limit: Int): List<ChartTrackSeed> {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val results = root["feed"]?.jsonObject?.get("results")?.jsonArray ?: return emptyList()
            val seeds = mutableListOf<ChartTrackSeed>()
            for ((idx, elem) in results.withIndex()) {
                val obj = elem.jsonObject
                val title = obj["name"]?.jsonPrimitive?.content?.trim().orEmpty()
                val artist = obj["artistName"]?.jsonPrimitive?.content?.trim().orEmpty()
                if (title.isNotBlank() && artist.isNotBlank()) {
                    seeds.add(ChartTrackSeed(rank = idx + 1, title = title, artist = artist))
                    if (seeds.size >= limit) break
                }
            }
            seeds
        }.getOrDefault(emptyList())
    }

    internal fun cleanQueryTitle(rawTitle: String): String {
        val stripped = PAREN_DECORATION_REGEX.replace(rawTitle, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return stripped.ifBlank { rawTitle.trim() }
    }

    internal fun scoreTrackMatch(
        targetTitle: String,
        targetArtist: String,
        candidateTitle: String,
        candidateArtist: String
    ): Int {
        val normTargetTitle = normalizeForMatch(cleanQueryTitle(targetTitle))
        val normCandTitle = normalizeForMatch(cleanQueryTitle(candidateTitle))
        if (normTargetTitle.isBlank() || normCandTitle.isBlank()) return -1

        var score = 0
        when {
            normCandTitle == normTargetTitle -> score += 100
            normCandTitle.startsWith(normTargetTitle) || normTargetTitle.startsWith(normCandTitle) -> score += 75
            normCandTitle.contains(normTargetTitle) || normTargetTitle.contains(normCandTitle) -> score += 55
            else -> {
                val targetWords = normTargetTitle.split(' ').filter { it.length >= 2 }.toSet()
                val candWords = normCandTitle.split(' ').filter { it.length >= 2 }.toSet()
                val overlap = targetWords.intersect(candWords).size
                if (targetWords.isEmpty() || overlap == 0) return -1
                val ratio = (overlap * 100) / targetWords.size
                if (ratio < 50) return -1
                score += (ratio / 2)
            }
        }

        val normTargetArtist = normalizeForMatch(targetArtist)
        val normCandArtist = normalizeForMatch(candidateArtist)
        if (normTargetArtist.isNotBlank() && normCandArtist.isNotBlank()) {
            val primaryTargetArtist = normTargetArtist.split(',').firstOrNull()?.trim().orEmpty()
            val targetArtistTokens = normTargetArtist.split(' ').filter { it.length >= 3 }.toSet()
            val candArtistTokens = normCandArtist.split(' ').filter { it.length >= 3 }.toSet()
            when {
                primaryTargetArtist.isNotBlank() && normCandArtist.contains(primaryTargetArtist) -> score += 45
                targetArtistTokens.intersect(candArtistTokens).isNotEmpty() -> score += 30
                normalizeForMatch(candidateTitle).contains(primaryTargetArtist) -> score += 20
            }
        }

        // Penalize slowed/lofi/remix/cover variants unless the chart song itself is one
        val targetIsAlternate = REMIX_OR_ALTERNATE_REGEX.containsMatchIn(targetTitle)
        val candIsAlternate = REMIX_OR_ALTERNATE_REGEX.containsMatchIn(candidateTitle)
        if (!targetIsAlternate && candIsAlternate) {
            score -= 40
        }

        return score
    }

    suspend fun fetchChartSeeds(
        country: OnlineCountry,
        window: OnlineChartWindow,
        limit: Int = 200,
        forceRefresh: Boolean = false
    ): List<ChartTrackSeed> = withContext(Dispatchers.IO) {
        if (country == OnlineCountry.IRAN) {
            // Spotify & Apple Music do not publish official charts for Iran; handled via YouTube Music Persian charts.
            return@withContext emptyList()
        }
        val cacheKey = "${country.code}|${window.id}"
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            chartSeedCache[cacheKey]?.let { (ts, cached) ->
                if (now - ts < CHART_CACHE_TTL_MS && cached.isNotEmpty()) {
                    return@withContext cached.take(limit)
                }
            }
        }

        // Fetch full chart (up to 200 rows) once so scroll pagination is instant with zero extra chart HTTP calls
        val fetchCount = maxOf(limit, 200)

        // 1. Primary: Live Spotify Daily / Weekly Chart via Kworb
        val cc = kworbCountryCode(country)
        val kworbSuffix = when (window) {
            OnlineChartWindow.DAY -> "daily"
            OnlineChartWindow.WEEK, OnlineChartWindow.MONTH -> "weekly"
        }
        val kworbUrl = "https://kworb.net/spotify/country/${cc}_$kworbSuffix.html"
        val kworbSeeds = runCatching {
            val html = fetchUrlText(kworbUrl)
            parseKworbChartHtml(html, fetchCount)
        }.getOrDefault(emptyList())

        if (kworbSeeds.isNotEmpty()) {
            chartSeedCache[cacheKey] = now to kworbSeeds
            return@withContext kworbSeeds.take(limit)
        }

        // 2. Fallback (Global): Official Spotify Charts public JSON endpoint
        if (country == OnlineCountry.GLOBAL) {
            val spotifyGlobalSeeds = runCatching {
                val payload = fetchUrlText("https://charts-spotify-com-service.spotify.com/public/v0/charts")
                parseSpotifyPublicGlobalJson(payload, fetchCount)
            }.getOrDefault(emptyList())
            if (spotifyGlobalSeeds.isNotEmpty()) {
                chartSeedCache[cacheKey] = now to spotifyGlobalSeeds
                return@withContext spotifyGlobalSeeds.take(limit)
            }
        }

        // 3. Fallback (Regional): Official Apple Music Most Played Songs RSS JSON
        val appleCode = appleCountryCode(country)
        val appleSeeds = runCatching {
            val payload = fetchUrlText(
                "https://rss.marketingtools.apple.com/api/v2/$appleCode/music/most-played/${fetchCount.coerceIn(10, 50)}/songs.json"
            )
            parseAppleMusicRssJson(payload, fetchCount)
        }.getOrDefault(emptyList())

        if (appleSeeds.isNotEmpty()) {
            chartSeedCache[cacheKey] = now to appleSeeds
        }
        appleSeeds.take(limit)
    }

    suspend fun resolveTrendingTracks(
        source: OnlineMusicSource,
        country: OnlineCountry,
        window: OnlineChartWindow,
        limit: Int = 25,
        forceRefresh: Boolean = false
    ): List<MusicItem> = resolveTrendingPage(
        source = source,
        country = country,
        window = window,
        offset = 0,
        pageSize = limit,
        forceRefresh = forceRefresh
    ).tracks

    suspend fun resolveTrendingPage(
        source: OnlineMusicSource,
        country: OnlineCountry,
        window: OnlineChartWindow,
        offset: Int = 0,
        pageSize: Int = 25,
        forceRefresh: Boolean = false,
        onProgress: (suspend (PagedChartResult) -> Unit)? = null
    ): PagedChartResult = withContext(Dispatchers.IO) {
        val targetCount = pageSize.coerceIn(1, 35)
        val allSeeds = fetchChartSeeds(
            country = country,
            window = window,
            limit = 200,
            forceRefresh = forceRefresh
        )
        if (allSeeds.isEmpty() || offset >= allSeeds.size) {
            return@withContext PagedChartResult(emptyList(), offset, hasMoreSeeds = false)
        }

        val pageSeeds = allSeeds.drop(offset).take(targetCount)
        if (pageSeeds.isEmpty()) {
            return@withContext PagedChartResult(emptyList(), offset, hasMoreSeeds = false)
        }

        val gate = Semaphore(10)
        val matchedByRank = sortedMapOf<Int, MusicItem>()
        val nextOffset = (offset + pageSeeds.size).coerceAtMost(allSeeds.size)
        fun resolvedPage(): PagedChartResult {
            val ranked = matchedByRank.entries.distinctBy { it.value.uri }
            return PagedChartResult(
                tracks = ranked.map { it.value },
                nextOffset = nextOffset,
                hasMoreSeeds = nextOffset < allSeeds.size,
                chartRanks = ranked.associate { it.value.uri.toString() to it.key }
            )
        }

        withTimeoutOrNull(8_500L) {
            coroutineScope {
                val matches = Channel<Pair<Int, MusicItem>>(Channel.UNLIMITED)
                val jobs = pageSeeds.map { seed ->
                    launch {
                        gate.withPermit {
                            val match = withTimeoutOrNull(4_000L) {
                                when (source) {
                                    OnlineMusicSource.JIOSAAVN ->
                                        JioSaavnClient.findBestMatch(seed.title, seed.artist)
                                    OnlineMusicSource.YOUTUBE_MUSIC ->
                                        YouTubeInnertubeClient.findBestMatch(seed.title, seed.artist)
                                }
                            }
                            if (match != null) matches.send(seed.rank to match)
                        }
                    }
                }
                launch {
                    jobs.joinAll()
                    matches.close()
                }
                for ((rank, match) in matches) {
                    matchedByRank[rank] = match
                    if (onProgress != null) onProgress(resolvedPage())
                }
            }
        }

        resolvedPage()
    }

    private suspend fun fetchUrlText(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
            )
            .header("Accept", "application/json,text/html;q=0.9,*/*;q=0.8")
            .build()
        return httpClient.newCall(req).awaitOnlineMusicBody()
    }

    private fun normalizeForMatch(input: String): String {
        val lower = input.lowercase().trim()
        return NON_ALNUM_REGEX.replace(lower, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun decodeHtmlEntities(input: String): String = input
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
}
