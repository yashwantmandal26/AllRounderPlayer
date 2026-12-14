package com.example.ymediaplayer.data.online

import android.net.Uri
import com.example.ymediaplayer.data.MusicItem
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Unauthenticated YouTube Music Innertube (`WEB_REMIX`) client for:
 * - Official song search, albums, playlists, and artists
 * - Live search autocomplete suggestions
 * - Day / Week / Month charts and vibe feeds
 * - Collection tracklist browsing and auto-radio queues (`RDAMVM`)
 */
object YouTubeInnertubeClient {
    const val SCHEME = "ytmusic"
    private const val MUSIC_BASE = "https://music.youtube.com/youtubei/v1"
    private const val MUSIC_ORIGIN = "https://music.youtube.com"
    private const val CLIENT_ID = "67"
    private const val CLIENT_NAME = "WEB_REMIX"
    private const val CLIENT_VERSION = "1.20260707.12.00"
    private const val WEB_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"

    private const val SEARCH_SONGS_PARAMS = "EgWKAQIIAWoMEAMQBBAJEAoQBRAV"
    private const val SEARCH_ALBUMS_PARAMS = "EgWKAQIYAWoMEAMQBBAJEAoQBRAV"
    private const val SEARCH_PLAYLISTS_PARAMS = "EgWKAQIoAWoMEAMQBBAJEAoQBRAV"
    private const val SEARCH_ARTISTS_PARAMS = "EgWKAQIgAWoMEAMQBBAJEAoQBRAV"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val httpClient = OkHttpClient.Builder()
        .cache(null)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedVisitorData: String? = null

    fun isYouTubeMusicUri(uri: Uri?): Boolean = uri?.scheme == SCHEME

    fun extractVideoId(uri: Uri?): String? {
        if (uri?.scheme != SCHEME) return null
        return uri.lastPathSegment?.takeIf { it.isNotBlank() }
    }

    fun buildTrackUri(videoId: String): Uri = Uri.parse("$SCHEME://track/$videoId")

    private val visitorLookup = kotlinx.coroutines.sync.Mutex()
    private var nextVisitorLookupMs = 0L

    suspend fun ensureVisitorData(): String? = withContext(Dispatchers.IO) {
        cachedVisitorData?.let { return@withContext it }
        visitorLookup.withLock {
            cachedVisitorData?.let { return@withLock it }
            if (SystemClock.elapsedRealtime() < nextVisitorLookupMs) return@withLock null

            val visitor = withTimeoutOrNull(1_500L) {
                runCatching {
                    val req = Request.Builder()
                        .url("https://www.youtube.com/sw.js_data")
                        .header("User-Agent", WEB_USER_AGENT)
                        .build()
                    val body = httpClient.newCall(req).awaitOnlineMusicBody()
                    val cleaned = body.substringAfter("\n", body.drop(5))
                    val element = json.parseToJsonElement(cleaned)
                    findString(element, "visitorData") ?: extractVisitorCookieString(element)
                }.getOrNull()
            }
            currentCoroutineContext().ensureActive()
            if (visitor != null) cachedVisitorData = visitor
            else nextVisitorLookupMs = SystemClock.elapsedRealtime() + 30_000L
            visitor
        }
    }

    private fun extractVisitorCookieString(element: JsonElement): String? {
        if (element is JsonArray) {
            for (child in element) {
                extractVisitorCookieString(child)?.let { return it }
            }
        } else if (element is JsonPrimitive && element.isString) {
            val s = element.content
            if (s.startsWith("Cg") && s.length in 18..64 && !s.contains(' ')) return s
        }
        return null
    }

    suspend fun searchSongs(query: String, limit: Int = 35): List<MusicItem> = withContext(Dispatchers.IO) {
        sortSongsByViews(searchSongsRaw(query), limit)
    }

    private suspend fun searchSongsRaw(
        query: String,
        isExactMatch: (MusicItem) -> Boolean = { false }
    ): List<Pair<MusicItem, Long>> {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return emptyList()

        val filtered = runCatching {
            val response = postMusic("search") {
                put("query", cleanQuery)
                put("params", SEARCH_SONGS_PARAMS)
            }
            parseSongItemsWithViews(response)
        }.getOrDefault(emptyList())

        if (filtered.size >= 5 || filtered.any { isExactMatch(it.first) }) return filtered

        val unfiltered = runCatching {
            val response = postMusic("search") { put("query", cleanQuery) }
            parseSongItemsWithViews(response)
        }.getOrDefault(emptyList())

        if (filtered.isEmpty()) return unfiltered
        val seen = filtered.mapTo(HashSet()) { it.first.path }
        return filtered + unfiltered.filter { seen.add(it.first.path) }
    }

    internal fun sortSongsByViews(itemsWithViews: List<Pair<MusicItem, Long>>, limit: Int): List<MusicItem> =
        itemsWithViews
            .sortedByDescending { it.second }
            .map { it.first }
            .take(limit)

    suspend fun findBestMatch(title: String, artist: String): MusicItem? = withContext(Dispatchers.IO) {
        val cleanTitle = SpotifyChartsClient.cleanQueryTitle(title)
        val primaryArtist = artist.split(',', '&', ';').firstOrNull()?.trim().orEmpty()
        val queries = listOfNotNull(
            "$cleanTitle $primaryArtist".trim().takeIf { it.isNotBlank() },
            cleanTitle.takeIf { it.isNotBlank() && it != "$cleanTitle $primaryArtist".trim() }
        )

        var bestItem: MusicItem? = null
        var bestScore = Int.MIN_VALUE
        for (q in queries) {
            val candidates = runCatching {
                searchSongsRaw(q) { item ->
                    isTrackLikeItem(item) && SpotifyChartsClient.scoreTrackMatch(title, artist, item.title, item.artist) >= 110
                }
            }
                .getOrDefault(emptyList())
                .map { it.first }
                .filter(::isTrackLikeItem)
                .take(8)
            for (cand in candidates) {
                val score = SpotifyChartsClient.scoreTrackMatch(title, artist, cand.title, cand.artist)
                if (score > bestScore) {
                    bestScore = score
                    bestItem = cand
                }
            }
            if (bestScore >= 110) break
        }
        if (bestScore >= 55) bestItem else null
    }

    suspend fun searchCollections(
        query: String,
        tab: OnlineSearchTab,
        limit: Int = 25
    ): List<OnlineCollection> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@withContext emptyList()
        val params = when (tab) {
            OnlineSearchTab.ALBUMS -> SEARCH_ALBUMS_PARAMS
            OnlineSearchTab.PLAYLISTS -> SEARCH_PLAYLISTS_PARAMS
            OnlineSearchTab.ARTISTS -> SEARCH_ARTISTS_PARAMS
            OnlineSearchTab.SONGS -> return@withContext emptyList()
        }
        val response = postMusic("search") {
            put("query", cleanQuery)
            put("params", params)
        }
        val rows = collectRenderers(response, "musicResponsiveListItemRenderer")
        rows.mapNotNull { row -> parseCollectionRow(row, tab) }
            .distinctBy { it.id }
            .take(limit)
    }

    suspend fun browseCollection(
        browseId: String,
        limit: Int = 50,
        fallbackArtworkUrl: String? = null
    ): List<MusicItem> =
        withContext(Dispatchers.IO) {
            val response = postMusic("browse") {
                put("browseId", browseId)
            }
            val pageAlbum = extractHeaderTitle(response)
            val pageArtist = extractHeaderSubtitleArtist(response)
            val pageArtwork = extractHeaderArtwork(response) ?: fallbackArtworkUrl
            val seen = HashSet<String>()
            val out = mutableListOf<MusicItem>()
            collectRenderers(response, "musicResponsiveListItemRenderer").forEach { row ->
                parseResponsiveRow(
                    row,
                    fallbackArtist = pageArtist,
                    fallbackAlbum = pageAlbum,
                    fallbackArtwork = pageArtwork
                )?.let { song ->
                    if (seen.add(song.path)) out.add(song)
                }
            }
            if (out.isEmpty()) {
                collectRenderers(response, "musicTwoRowItemRenderer").forEach { card ->
                    parseTwoRowSong(card)?.let { song ->
                        if (seen.add(song.path)) out.add(song)
                    }
                }
            }
            out.take(limit)
        }

    suspend fun getSearchSuggestions(input: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = input.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        runCatching {
            val response = postMusic("music/get_search_suggestions") {
                put("input", trimmed)
            }
            collectRenderers(response, "searchSuggestionRenderer")
                .mapNotNull { renderer ->
                    renderer.o("navigationEndpoint").o("searchEndpoint").s("query")
                        ?: renderer.o("suggestion").runs().takeIf { it.isNotBlank() }
                }
                .distinct()
                .take(8)
        }.getOrDefault(emptyList())
    }

    suspend fun getRadioQueue(videoId: String, limit: Int = 20): List<MusicItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                val response = postMusic("next") {
                    put("videoId", videoId)
                    put("playlistId", "RDAMVM$videoId")
                    put("isAudioOnly", true)
                }
                val out = mutableListOf<MusicItem>()
                val seen = HashSet<String>()
                seen.add(videoId)
                collectRenderers(response, "playlistPanelVideoRenderer").forEach { item ->
                    val id = item.s("videoId")
                        ?: item.o("navigationEndpoint").o("watchEndpoint").s("videoId")
                        ?: return@forEach
                    if (!seen.add(id)) return@forEach
                    val title = item.o("title").runs()
                    if (title.isBlank()) return@forEach
                    val subtitleRuns = item.o("longBylineText").a("runs")
                        ?: item.o("shortBylineText").a("runs")
                        ?: emptyList()
                    val artist = subtitleRuns.firstOrNull().s("text")?.trim().orEmpty().ifBlank { "YouTube Music" }
                    val durationText = item.o("lengthText").runs()
                    val artwork = upgradeArtworkUrl(item.o("thumbnail").a("thumbnails").best())
                    out.add(toMusicItem(id, title, artist, "YT Music Radio", parseDurationMs(durationText), artwork))
                }
                out.take(limit)
            }.getOrDefault(emptyList())
        }

    suspend fun getDiscoveryTracks(
        vibe: OnlineVibeFilter,
        language: OnlineLanguage,
        window: OnlineChartWindow,
        limit: Int = 35,
        country: OnlineCountry = OnlineCountry.INDIA
    ): List<MusicItem> = withContext(Dispatchers.IO) {
        val langHint = language.queryHint
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)

        if (vibe == OnlineVibeFilter.TRENDING) {
            if (language == OnlineLanguage.ALL) {
                if (country == OnlineCountry.IRAN) {
                    return@withContext getIranTrendingPage(window, pageIndex = 0, limit = limit)
                }
                return@withContext getCharts(country.code, window, limit)
            }

            // Language-specific real charts: check FEmusic_charts Languages carousel first
            val langChartBrowseId = runCatching {
                findLanguageChartBrowseId(country.code, language)
            }.getOrNull()
            if (langChartBrowseId != null) {
                val chartTracks = runCatching { browseCollection(langChartBrowseId, limit + 10) }
                    .getOrDefault(emptyList())
                    .filter(::isTrackLikeItem)
                if (chartTracks.isNotEmpty()) return@withContext chartTracks.take(limit)
            }

            // Fallback: curated playlists for that language (avoiding mixes/radios & all-time view sorting)
            val playlistQuery = when (window) {
                OnlineChartWindow.DAY -> "Trending $langHint songs $currentYear"
                OnlineChartWindow.WEEK -> "Top $langHint songs $currentYear"
                OnlineChartWindow.MONTH -> "Top $langHint hits $currentYear"
            }
            val playlistHit = runCatching {
                searchCollections(playlistQuery, OnlineSearchTab.PLAYLISTS, 5)
                    .firstOrNull { !MIX_OR_COMPILATION_REGEX.containsMatchIn(it.title) }
            }.getOrNull()
            val fromPlaylist = playlistHit?.let {
                runCatching { browseCollection(it.id, limit + 10) }.getOrNull()
            }.orEmpty().filter(::isTrackLikeItem)
            if (fromPlaylist.isNotEmpty()) return@withContext fromPlaylist.take(limit)

            val freshSearch = searchSongsRaw("Latest $langHint songs $currentYear")
                .map { it.first }
                .filter(::isTrackLikeItem)
            return@withContext freshSearch.take(limit)
        }

        if (vibe == OnlineVibeFilter.NEW_RELEASES) {
            if (language == OnlineLanguage.ALL) {
                return@withContext getExploreNewReleases(country.code, limit)
            }
            val freshLangSongs = searchSongsRaw("New $langHint songs $currentYear")
                .map { it.first }
                .filter(::isTrackLikeItem)
            if (freshLangSongs.isNotEmpty()) return@withContext freshLangSongs.take(limit)
        }

        val vibeQuery = when (vibe) {
            OnlineVibeFilter.NEW_RELEASES -> "New $langHint songs $currentYear"
            OnlineVibeFilter.VIRAL -> if (langHint.isBlank()) "Viral hit songs India" else "Viral $langHint songs"
            OnlineVibeFilter.ROMANTIC -> if (langHint.isBlank()) "Romantic Hindi love songs" else "Romantic $langHint songs"
            OnlineVibeFilter.SAD -> if (langHint.isBlank()) "Sad Hindi soulful songs" else "Sad $langHint songs"
            OnlineVibeFilter.PARTY -> if (langHint.isBlank()) "Bollywood party dance hits" else "$langHint party dance songs"
            OnlineVibeFilter.LOFI -> if (langHint.isBlank()) "Hindi lofi chill songs" else "$langHint lofi chill songs"
            OnlineVibeFilter.EVERGREEN_90S -> if (langHint.isBlank()) "90s Bollywood evergreen songs" else "90s $langHint classic songs"
            OnlineVibeFilter.DEVOTIONAL -> if (langHint.isBlank()) "Hindi devotional bhajan songs" else "$langHint devotional songs"
            OnlineVibeFilter.TRENDING -> "Top hits"
        }
        searchSongs(vibeQuery, limit).filter(::isTrackLikeItem)
    }

    private data class ChartCardEntry(val carouselTitle: String, val title: String, val browseId: String)

    private suspend fun fetchChartDirectory(region: String): List<ChartCardEntry> {
        val gl = if (region == "ZZ") "US" else region
        val response = postMusic("browse", region = gl) {
            put("browseId", "FEmusic_charts")
            if (region != "ZZ") {
                putJsonObject("formData") {
                    putJsonArray("selectedValues") {
                        add(JsonPrimitive(region))
                    }
                }
            }
        }
        val entries = mutableListOf<ChartCardEntry>()
        collectRenderers(response, "musicCarouselShelfRenderer").forEach { carousel ->
            val carouselTitle = carousel.o("header")
                .o("musicCarouselShelfBasicHeaderRenderer")
                .o("title")
                .runs()
            carousel.a("contents").orEmpty().forEach { itemElem ->
                val card = itemElem.o("musicTwoRowItemRenderer") ?: return@forEach
                val browseId = card.o("navigationEndpoint").o("browseEndpoint").s("browseId")
                    ?.takeIf { it.isNotBlank() } ?: return@forEach
                val title = card.o("title").runs()
                if (title.isNotBlank()) {
                    entries.add(ChartCardEntry(carouselTitle, title, browseId))
                }
            }
        }
        return entries
    }

    private suspend fun findLanguageChartBrowseId(region: String, language: OnlineLanguage): String? {
        val entries = fetchChartDirectory(region)
        val needle = when (language) {
            OnlineLanguage.ENGLISH -> "international"
            else -> language.shortLabel.lowercase(Locale.ROOT)
        }
        return entries.firstOrNull { entry ->
            entry.title.lowercase(Locale.ROOT).contains(needle)
        }?.browseId
    }

    suspend fun getCharts(
        region: String = "IN",
        window: OnlineChartWindow = OnlineChartWindow.DAY,
        limit: Int = 35
    ): List<MusicItem> = withContext(Dispatchers.IO) {
        val directory = runCatching { fetchChartDirectory(region) }.getOrDefault(emptyList())
        val videoCharts = directory.filter {
            it.carouselTitle.contains("chart", ignoreCase = true) ||
                it.title.contains("trending", ignoreCase = true) ||
                it.title.contains("daily", ignoreCase = true) ||
                it.title.contains("top 100", ignoreCase = true)
        }

        val trending20Id = videoCharts.firstOrNull {
            it.title.contains("trending", ignoreCase = true)
        }?.browseId ?: if (region == "IN") INDIA_TRENDING_20_BROWSE_ID else null

        val dailyTopId = videoCharts.firstOrNull {
            it.title.contains("daily", ignoreCase = true)
        }?.browseId ?: if (region == "IN") INDIA_DAILY_TOP_BROWSE_ID else null

        val top100Id = videoCharts.firstOrNull {
            it.title.contains("top 100 music videos", ignoreCase = true) ||
                (it.title.contains("top 100", ignoreCase = true) && !it.title.contains("live", ignoreCase = true))
        }?.browseId ?: if (region == "IN") INDIA_TOP_100_BROWSE_ID else null

        val orderedIds = when (window) {
            OnlineChartWindow.DAY -> listOfNotNull(trending20Id, dailyTopId, top100Id).distinct()
            OnlineChartWindow.WEEK -> listOfNotNull(dailyTopId, top100Id, trending20Id).distinct()
            OnlineChartWindow.MONTH -> listOfNotNull(top100Id, dailyTopId, trending20Id).distinct()
        }

        val seen = HashSet<String>()
        val tracks = mutableListOf<MusicItem>()
        for (browseId in orderedIds) {
            val fetched = runCatching { browseCollection(browseId, limit + 10) }
                .getOrDefault(emptyList())
                .filter(::isTrackLikeItem)
            for (song in fetched) {
                if (seen.add(song.path)) {
                    tracks.add(song)
                    if (tracks.size >= limit) break
                }
            }
            if (tracks.size >= limit) break
        }
        if (tracks.isNotEmpty()) return@withContext tracks.take(limit)

        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        searchSongsRaw("Trending songs $currentYear")
            .map { it.first }
            .filter(::isTrackLikeItem)
            .take(limit)
    }

    /**
     * Fetches real Persian / Iranian trending playlists & fresh Persian hits page-by-page
     * for Iran (`OnlineCountry.IRAN`), since Spotify/Apple/YouTube regional charts do not publish `IR`.
     */
    suspend fun getIranTrendingPage(
        window: OnlineChartWindow,
        pageIndex: Int = 0,
        limit: Int = 25
    ): List<MusicItem> = withContext(Dispatchers.IO) {
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val queries = when (window) {
            OnlineChartWindow.DAY -> listOf(
                "Trending Persian Songs $currentYear",
                "Top Persian Hits $currentYear",
                "Iran Top 50 Persian",
                "New Persian Music $currentYear",
                "Persian Pop Hits"
            )
            OnlineChartWindow.WEEK -> listOf(
                "Top Persian Hits $currentYear",
                "Iran Top 50 Persian",
                "Trending Persian Songs $currentYear",
                "Best Persian Songs $currentYear",
                "Persian Pop Hits"
            )
            OnlineChartWindow.MONTH -> listOf(
                "Iran Top 50 Persian",
                "Best Persian Songs $currentYear",
                "Top Persian Hits $currentYear",
                "Popular Iranian Songs",
                "Persian Pop Hits"
            )
        }
        val query = queries.getOrNull(pageIndex) ?: return@withContext emptyList()
        val playlists = runCatching {
            searchCollections(query, OnlineSearchTab.PLAYLISTS, 4)
                .filter { !MIX_OR_COMPILATION_REGEX.containsMatchIn(it.title) }
        }.getOrDefault(emptyList())

        val seen = HashSet<String>()
        val collected = mutableListOf<MusicItem>()
        for (pl in playlists.take(2)) {
            val tracks = runCatching { browseCollection(pl.id, limit + 15) }
                .getOrDefault(emptyList())
                .filter(::isTrackLikeItem)
            for (t in tracks) {
                if (seen.add(t.uri.toString())) {
                    collected.add(t)
                    if (collected.size >= limit) return@withContext collected
                }
            }
        }
        val raw = runCatching { searchSongsRaw(query) }
            .getOrDefault(emptyList())
            .map { it.first }
            .filter(::isTrackLikeItem)
        for (t in raw) {
            if (seen.add(t.uri.toString())) {
                collected.add(t)
                if (collected.size >= limit) break
            }
        }
        collected
    }

    /**
     * Fetches additional real chart / new-release pages for continuous scroll beyond the primary chart.
     */
    suspend fun getExtraTrendingPage(
        country: OnlineCountry,
        window: OnlineChartWindow,
        pageIndex: Int,
        limit: Int = 25
    ): List<MusicItem> = withContext(Dispatchers.IO) {
        if (country == OnlineCountry.IRAN) {
            return@withContext getIranTrendingPage(window, pageIndex + 1, limit)
        }
        val region = country.code
        val gl = if (region == "ZZ") "US" else region
        return@withContext when (pageIndex) {
            0 -> getCharts(region, OnlineChartWindow.MONTH, 100)
                .drop(25)
                .take(limit)
                .ifEmpty { getExploreNewReleases(gl, limit) }
            1 -> getExploreNewReleases(gl, limit + 25)
            else -> {
                val directory = runCatching { fetchChartDirectory(region) }.getOrDefault(emptyList())
                val candidateIds = directory.map { it.browseId }.distinct()
                val targetId = candidateIds.getOrNull(pageIndex) ?: return@withContext emptyList()
                runCatching { browseCollection(targetId, limit + 10) }
                    .getOrDefault(emptyList())
                    .filter(::isTrackLikeItem)
                    .take(limit)
            }
        }
    }

    suspend fun getExploreNewReleases(region: String = "IN", limit: Int = 35): List<MusicItem> =
        withContext(Dispatchers.IO) {
            val gl = if (region == "ZZ") "US" else region
            val seen = HashSet<String>()
            val out = mutableListOf<MusicItem>()

            // 1. Official New Release Music Videos grid (up to 100 fresh songs)
            runCatching {
                val resp = postMusic("browse", region = gl) {
                    put("browseId", "FEmusic_new_releases_videos")
                }
                parseSongItems(resp).filter(::isTrackLikeItem).forEach { song ->
                    if (seen.add(song.path)) out.add(song)
                }
            }

            // 2. Fallback to FEmusic_explore & FEmusic_new_releases_albums if needed
            if (out.size < limit) {
                runCatching {
                    val exploreResp = postMusic("browse", region = gl) {
                        put("browseId", "FEmusic_explore")
                    }
                    parseSongItems(exploreResp).filter(::isTrackLikeItem).forEach { song ->
                        if (seen.add(song.path)) out.add(song)
                    }
                }
            }

            if (out.size < limit) {
                runCatching {
                    val albumsResp = postMusic("browse", region = gl) {
                        put("browseId", "FEmusic_new_releases_albums")
                    }
                    val albumIds = collectRenderers(albumsResp, "musicTwoRowItemRenderer")
                        .mapNotNull { it.o("navigationEndpoint").o("browseEndpoint").s("browseId") }
                        .filter { it.startsWith("MPRE") }
                        .take(5)
                    for (albumId in albumIds) {
                        if (out.size >= limit) break
                        runCatching { browseCollection(albumId, 4) }.getOrDefault(emptyList())
                            .filter(::isTrackLikeItem)
                            .forEach { song ->
                                if (seen.add(song.path)) out.add(song)
                            }
                    }
                }
            }

            if (out.isNotEmpty()) return@withContext out.take(limit)
            val currentYear = Calendar.getInstance().get(Calendar.YEAR)
            searchSongsRaw("New music releases $currentYear")
                .map { it.first }
                .filter(::isTrackLikeItem)
                .take(limit)
        }

    private suspend fun postMusic(
        endpoint: String,
        region: String = "IN",
        bodyExtras: JsonObjectBuilder.() -> Unit
    ): JsonObject {
        val visitor = ensureVisitorData()
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", CLIENT_NAME)
                    put("clientVersion", CLIENT_VERSION)
                    put("hl", "en")
                    put("gl", region)
                    visitor?.let { put("visitorData", it) }
                }
                putJsonObject("user") {
                    put("lockedSafetyMode", false)
                }
                putJsonObject("request") {
                    put("useSsl", true)
                }
            }
            bodyExtras()
        }.toString()

        val request = Request.Builder()
            .url("$MUSIC_BASE/$endpoint?prettyPrint=false")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Content-Type", "application/json")
            .header("User-Agent", WEB_USER_AGENT)
            .header("Origin", MUSIC_ORIGIN)
            .header("X-Origin", MUSIC_ORIGIN)
            .header("Referer", "$MUSIC_ORIGIN/")
            .header("X-YouTube-Client-Name", CLIENT_ID)
            .header("X-YouTube-Client-Version", CLIENT_VERSION)
            .header("Accept-Language", "en-IN,en;q=0.9")
            .apply {
                visitor?.let { header("X-Goog-Visitor-Id", it) }
            }
            .build()

        val rawBody = httpClient.newCall(request).awaitOnlineMusicBody()
        return json.parseToJsonElement(rawBody).jsonObject
    }

    private fun parseCollectionRow(renderer: JsonObject, tab: OnlineSearchTab): OnlineCollection? {
        val endpoint = renderer.o("navigationEndpoint").o("browseEndpoint") ?: return null
        val browseId = endpoint.s("browseId")?.takeIf { it.isNotBlank() } ?: return null
        val columns = renderer.a("flexColumns").orEmpty()
        val title = columns.getOrNull(0)
            .o("musicResponsiveListItemFlexColumnRenderer").o("text").runs()
        if (title.isBlank()) return null
        val subtitle = columns.getOrNull(1)
            .o("musicResponsiveListItemFlexColumnRenderer").o("text").runs()
        val artwork = upgradeArtworkUrl(
            renderer.o("thumbnail").o("musicThumbnailRenderer").o("thumbnail").a("thumbnails").best()
        )
        return OnlineCollection(
            id = browseId,
            title = title,
            subtitle = subtitle.ifBlank { tab.label },
            artworkUrl = artwork,
            source = OnlineMusicSource.YOUTUBE_MUSIC,
            type = tab
        )
    }

    private fun extractHeaderTitle(root: JsonObject): String? {
        val header = root["header"]
        return (header.o("musicResponsiveHeaderRenderer")
            ?: header.o("musicDetailHeaderRenderer")
            ?: header.o("musicImmersiveHeaderRenderer"))
            ?.o("title")?.runs()?.takeIf { it.isNotBlank() }
    }

    private fun extractHeaderSubtitleArtist(root: JsonObject): String? {
        val header = root["header"]
        val renderer = header.o("musicResponsiveHeaderRenderer")
            ?: header.o("musicDetailHeaderRenderer")
            ?: return null
        return renderer.o("straplineTextOne").runs().takeIf { it.isNotBlank() }
    }

    private fun extractHeaderArtwork(root: JsonObject): String? {
        val header = root["header"]
        val renderer = header.o("musicResponsiveHeaderRenderer")
            ?: header.o("musicDetailHeaderRenderer")
            ?: header.o("musicImmersiveHeaderRenderer")
            ?: return null
        val thumbs = renderer.o("thumbnail").o("musicThumbnailRenderer").o("thumbnail").a("thumbnails")
            ?: renderer.o("thumbnail").o("croppedSquareThumbnailRenderer").o("thumbnail").a("thumbnails")
        return upgradeArtworkUrl(thumbs.best())
    }

    private fun parseSongItems(root: JsonObject): List<MusicItem> =
        parseSongItemsWithViews(root).map { it.first }

    private fun parseSongItemsWithViews(root: JsonObject): List<Pair<MusicItem, Long>> {
        val seenVideoIds = HashSet<String>()
        val items = mutableListOf<Pair<MusicItem, Long>>()

        collectRenderers(root, "musicCardShelfRenderer").forEach { card ->
            parseCardShelfSongWithViews(card)?.let { pair ->
                if (seenVideoIds.add(pair.first.path)) items.add(pair)
            }
        }

        collectRenderers(root, "musicResponsiveListItemRenderer").forEach { row ->
            parseResponsiveRowWithViews(row)?.let { pair ->
                if (seenVideoIds.add(pair.first.path)) items.add(pair)
            }
        }

        collectRenderers(root, "musicTwoRowItemRenderer").forEach { card ->
            parseTwoRowSongWithViews(card)?.let { pair ->
                if (seenVideoIds.add(pair.first.path)) items.add(pair)
            }
        }

        return items
    }

    private fun parseCardShelfSongWithViews(card: JsonObject): Pair<MusicItem, Long>? {
        val videoId = card.o("onTap").o("watchEndpoint").s("videoId") ?: return null
        val title = card.o("title").runs()
        if (title.isBlank()) return null

        val subtitleRuns = card.o("subtitle").a("runs").orEmpty()
        val subtitle = subtitleRuns.joinToString("") { it.s("text").orEmpty() }
        val parts = subtitle.split(" • ").map { it.trim() }.filter { it.isNotBlank() }
        val durationMs = parseDurationMs(parts.lastOrNull())
        val artist = parts.firstOrNull { !isNonArtistPart(it) } ?: "YouTube Music"
        val artwork = upgradeArtworkUrl(
            card.o("thumbnail").o("musicThumbnailRenderer").o("thumbnail").a("thumbnails").best()
        )
        val views = parseViewCountFromParts(parts)
        return toMusicItem(videoId, title, artist, "YouTube Music", durationMs, artwork) to views
    }

    private fun parseResponsiveRow(
        renderer: JsonObject,
        fallbackArtist: String? = null,
        fallbackAlbum: String? = null,
        fallbackArtwork: String? = null
    ): MusicItem? = parseResponsiveRowWithViews(renderer, fallbackArtist, fallbackAlbum, fallbackArtwork)?.first

    private fun parseResponsiveRowWithViews(
        renderer: JsonObject,
        fallbackArtist: String? = null,
        fallbackAlbum: String? = null,
        fallbackArtwork: String? = null
    ): Pair<MusicItem, Long>? {
        val videoId = renderer.o("playlistItemData").s("videoId")
            ?: renderer.o("overlay")
                .o("musicItemThumbnailOverlayRenderer").o("content")
                .o("musicPlayButtonRenderer").o("playNavigationEndpoint")
                .o("watchEndpoint").s("videoId")
            ?: return null

        val columns = renderer.a("flexColumns").orEmpty()
        val title = columns.getOrNull(0)
            .o("musicResponsiveListItemFlexColumnRenderer").o("text").runs()
        if (title.isBlank()) return null

        val subtitleRuns = columns.getOrNull(1)
            .o("musicResponsiveListItemFlexColumnRenderer").o("text").a("runs").orEmpty()
        val subtitle = subtitleRuns.joinToString("") { it.s("text").orEmpty() }
        val parts = subtitle.split(" • ").map { it.trim() }.filter { it.isNotBlank() }

        val durationText = parts.lastOrNull()?.takeIf { DURATION_REGEX.matches(it) }
            ?: renderer.a("fixedColumns").orEmpty().firstNotNullOfOrNull { col ->
                col.o("musicResponsiveListItemFixedColumnRenderer")
                    .o("text").runs().takeIf { DURATION_REGEX.matches(it) }
            }
        val durationMs = parseDurationMs(durationText)

        val linkedArtists = subtitleRuns.mapNotNull { run ->
            val pageType = run.o("navigationEndpoint").o("browseEndpoint")
                .o("browseEndpointContextSupportedConfigs")
                .o("browseEndpointContextMusicConfig").s("pageType").orEmpty()
            if (pageType.contains("ARTIST")) run.s("text")?.trim() else null
        }.distinct().joinToString(", ").takeIf { it.isNotBlank() }

        val linkedAlbum = subtitleRuns.firstNotNullOfOrNull { run ->
            val pageType = run.o("navigationEndpoint").o("browseEndpoint")
                .o("browseEndpointContextSupportedConfigs")
                .o("browseEndpointContextMusicConfig").s("pageType").orEmpty()
            if (pageType.contains("ALBUM")) run.s("text")?.trim() else null
        }

        val artist = linkedArtists
            ?: parts.firstOrNull { !isNonArtistPart(it) }
            ?: fallbackArtist
            ?: "YouTube Music"
        val albumName = linkedAlbum ?: fallbackAlbum
        val album = albumName?.let { "YT Music · $it" } ?: "YouTube Music"
        val artwork = upgradeArtworkUrl(
            renderer.o("thumbnail").o("musicThumbnailRenderer").o("thumbnail").a("thumbnails").best()
        ) ?: fallbackArtwork
        val views = extractResponsiveRowViewCount(renderer)
        return toMusicItem(videoId, title, artist, album, durationMs, artwork) to views
    }

    internal fun extractResponsiveRowViewCountJson(rowJson: String): Long =
        runCatching { extractResponsiveRowViewCount(json.parseToJsonElement(rowJson).jsonObject) }
            .getOrDefault(0L)

    private fun extractResponsiveRowViewCount(renderer: JsonObject): Long {
        val columns = renderer.a("flexColumns").orEmpty()
        var best = 0L
        columns.drop(1).forEach { col ->
            val colText = col.o("musicResponsiveListItemFlexColumnRenderer").o("text").runs()
            if (colText.isNotBlank()) {
                val colParts = colText.split(" • ").map { it.trim() }.filter { it.isNotBlank() }
                val parsed = parseViewCountFromParts(colParts).coerceAtLeast(parseViewCount(colText))
                if (parsed > best) best = parsed
            }
        }
        return best
    }

    private fun parseTwoRowSong(renderer: JsonObject): MusicItem? =
        parseTwoRowSongWithViews(renderer)?.first

    private fun parseTwoRowSongWithViews(renderer: JsonObject): Pair<MusicItem, Long>? {
        val videoId = renderer.o("navigationEndpoint").o("watchEndpoint").s("videoId")
            ?: renderer.o("thumbnailOverlay")
                .o("musicItemThumbnailOverlayRenderer").o("content")
                .o("musicPlayButtonRenderer").o("playNavigationEndpoint")
                .o("watchEndpoint").s("videoId")
            ?: return null
        val title = renderer.o("title").runs()
        if (title.isBlank()) return null

        val subtitle = renderer.o("subtitle").runs()
        val parts = subtitle.split(" • ").map { it.trim() }.filter { it.isNotBlank() }
        val durationMs = parts.firstNotNullOfOrNull { seg ->
            parseDurationMs(seg).takeIf { it > 0L }
        } ?: 0L
        val artist = parts.firstOrNull { !isNonArtistPart(it) } ?: "YouTube Music"
        val artwork = upgradeArtworkUrl(
            renderer.o("thumbnailRenderer").o("musicThumbnailRenderer").o("thumbnail").a("thumbnails").best()
        )
        val views = parseViewCountFromParts(parts)
        return toMusicItem(videoId, title, artist, "YouTube Music", durationMs, artwork) to views
    }

    private fun toMusicItem(
        videoId: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        artworkUrl: String?
    ): MusicItem = MusicItem(
        id = stableNegativeId("ytm:$videoId"),
        uri = buildTrackUri(videoId),
        title = title,
        artist = artist,
        album = album,
        albumId = 0L,
        duration = durationMs,
        size = 0L,
        path = "https://music.youtube.com/watch?v=$videoId",
        artworkUri = artworkUrl?.let(Uri::parse)
    )

    private fun upgradeArtworkUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return url
            .replace(Regex("^http://"), "https://")
            .replace(Regex("=w\\d+-h\\d+(-[^&\\s]+)?"), "=w1080-h1080-l95-rj")
            .replace(Regex("=s\\d+(-[^&\\s]+)?"), "=s1080")
    }

    internal fun isTrackLikeItem(item: MusicItem): Boolean {
        if (item.duration > MAX_SINGLE_TRACK_DURATION_MS) return false
        return !MIX_OR_COMPILATION_REGEX.containsMatchIn(item.title)
    }

    private fun isNonArtistPart(segment: String): Boolean {
        val lower = segment.lowercase(Locale.ROOT)
        return lower in TYPE_WORDS ||
            DURATION_REGEX.matches(segment) ||
            VERBOSE_DURATION_REGEX.matches(segment) ||
            TALLY_REGEX.matches(segment)
    }

    internal fun parseDurationMs(text: String?): Long {
        if (text.isNullOrBlank()) return 0L
        val trimmed = text.trim()
        if (DURATION_REGEX.matches(trimmed)) {
            val segments = trimmed.split(':').mapNotNull { it.toLongOrNull() }
            return when (segments.size) {
                2 -> (segments[0] * 60L + segments[1]) * 1000L
                3 -> (segments[0] * 3600L + segments[1] * 60L + segments[2]) * 1000L
                else -> 0L
            }
        }
        val verbose = VERBOSE_DURATION_REGEX.matchEntire(trimmed) ?: return 0L
        val hrs = verbose.groupValues[1].toLongOrNull() ?: 0L
        val mins = verbose.groupValues[2].toLongOrNull() ?: 0L
        val secs = verbose.groupValues[3].toLongOrNull() ?: 0L
        return if (hrs == 0L && mins == 0L && secs == 0L) 0L else (hrs * 3600L + mins * 60L + secs) * 1000L
    }

    private fun collectRenderers(root: JsonElement, name: String): List<JsonObject> {
        val out = mutableListOf<JsonObject>()
        fun walk(node: JsonElement) {
            when (node) {
                is JsonObject -> {
                    (node[name] as? JsonObject)?.let(out::add)
                    node.values.forEach(::walk)
                }
                is JsonArray -> node.forEach(::walk)
                else -> Unit
            }
        }
        walk(root)
        return out
    }

    private fun findString(element: JsonElement, key: String): String? = when (element) {
        is JsonObject -> (element[key] as? JsonPrimitive)?.contentOrNull
            ?: element.values.firstNotNullOfOrNull { findString(it, key) }
        is JsonArray -> element.firstNotNullOfOrNull { findString(it, key) }
        else -> null
    }

    private fun JsonElement?.o(key: String): JsonObject? = (this as? JsonObject)?.get(key) as? JsonObject
    private fun JsonElement?.a(key: String): JsonArray? = (this as? JsonObject)?.get(key) as? JsonArray
    private fun JsonElement?.s(key: String): String? = ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.contentOrNull
    private fun JsonElement?.runs(): String =
        this.a("runs")?.joinToString("") { it.s("text").orEmpty() }.orEmpty()
    private fun JsonArray?.best(): String? = this
        ?.maxByOrNull { elem ->
            val obj = elem as? JsonObject ?: return@maxByOrNull 0
            val w = (obj["width"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
            val h = (obj["height"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
            w * h
        }?.s("url") ?: this?.lastOrNull().s("url")

    private fun parseViewCountFromParts(parts: List<String>): Long =
        parts.maxOfOrNull(::parseViewCount) ?: 0L

    internal fun parseViewCount(segment: String): Long {
        val match = VIEW_COUNT_REGEX.find(segment.trim()) ?: return 0L
        val rawNum = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: return 0L
        val multiplier = when (match.groupValues[2].uppercase(Locale.ROOT)) {
            "K" -> 1_000.0
            "M" -> 1_000_000.0
            "B" -> 1_000_000_000.0
            else -> 1.0
        }
        return (rawNum * multiplier).toLong().coerceAtLeast(0L)
    }

    private const val INDIA_TRENDING_20_BROWSE_ID = "VLOLAK5uy_lSTp1DIuzZBUyee3kDsXwPgP25WdfwB40"
    private const val INDIA_DAILY_TOP_BROWSE_ID = "VLPL4fGSI1pDJn5oibdgJt8Hy0-dr2B7kSs2"
    private const val INDIA_TOP_100_BROWSE_ID = "VLPL4fGSI1pDJn40WjZ6utkIuj2rNg-7iGsq"
    private const val MAX_SINGLE_TRACK_DURATION_MS = 12 * 60_000L

    private val DURATION_REGEX = Regex("""^\d{1,2}(:\d{2}){1,2}$""")
    private val VERBOSE_DURATION_REGEX = Regex(
        """^(?:(\d+)\s*hrs?\s*)?(?:(\d+)\s*mins?\s*)?(?:(\d+)\s*secs?)?$""",
        RegexOption.IGNORE_CASE
    )
    private val MIX_OR_COMPILATION_REGEX = Regex(
        """\b(jukebox|non[- ]?stop|megamix|mashup|full album|top hits mix|hits mix|party mix|dj mix|radio|back to back|1 hour|2 hours|best of)\b""",
        RegexOption.IGNORE_CASE
    )
    private val TYPE_WORDS = setOf("song", "video", "album", "single", "ep", "artist", "playlist", "episode")
    private val VIEW_COUNT_REGEX = Regex(
        """^([\d.,]+)\s*([KMB])?\s+(plays|views)\b.*""",
        RegexOption.IGNORE_CASE
    )
    private val TALLY_REGEX = Regex(
        """^[\d.,]+\s*[KMB]?\s+(plays|views|likes|songs|tracks|subscribers)\b.*""",
        RegexOption.IGNORE_CASE
    )
}
