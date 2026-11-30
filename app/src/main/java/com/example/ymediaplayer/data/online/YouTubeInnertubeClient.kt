package com.example.ymediaplayer.data.online

import android.net.Uri
import com.example.ymediaplayer.data.MusicItem
import kotlinx.coroutines.Dispatchers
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
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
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

    suspend fun ensureVisitorData(): String? = withContext(Dispatchers.IO) {
        cachedVisitorData?.let { return@withContext it }
        runCatching {
            val req = Request.Builder()
                .url("https://www.youtube.com/sw.js_data")
                .header("User-Agent", WEB_USER_AGENT)
                .build()
            val body = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body.string()
            }
            val cleaned = body.substringAfter("\n", body.drop(5))
            val element = json.parseToJsonElement(cleaned)
            findString(element, "visitorData") ?: extractVisitorCookieString(element)
        }.getOrNull()?.also { cachedVisitorData = it }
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
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@withContext emptyList()

        val filtered = runCatching {
            val response = postMusic("search") {
                put("query", cleanQuery)
                put("params", SEARCH_SONGS_PARAMS)
            }
            parseSongItemsWithViews(response)
        }.getOrDefault(emptyList())

        val results = if (filtered.isNotEmpty()) {
            filtered
        } else {
            val unfiltered = postMusic("search") { put("query", cleanQuery) }
            parseSongItemsWithViews(unfiltered)
        }
        sortSongsByViews(results, limit)
    }

    internal fun sortSongsByViews(itemsWithViews: List<Pair<MusicItem, Long>>, limit: Int): List<MusicItem> =
        itemsWithViews
            .sortedByDescending { it.second }
            .map { it.first }
            .take(limit)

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
        limit: Int = 35
    ): List<MusicItem> = withContext(Dispatchers.IO) {
        val langHint = language.queryHint

        if (vibe == OnlineVibeFilter.TRENDING) {
            if (language == OnlineLanguage.ALL) {
                val windowResults = when (window) {
                    OnlineChartWindow.DAY -> getCharts("IN", limit)
                    OnlineChartWindow.WEEK -> {
                        val chartCollection = searchCollections("Top 100 Songs India", OnlineSearchTab.PLAYLISTS, 3)
                            .firstOrNull()
                        val tracks = chartCollection?.let { runCatching { browseCollection(it.id, limit) }.getOrNull() }
                        if (!tracks.isNullOrEmpty()) tracks else searchSongs("Top songs this week India", limit)
                    }
                    OnlineChartWindow.MONTH -> {
                        val chartCollection = searchCollections("Top Hits Monthly India", OnlineSearchTab.PLAYLISTS, 3)
                            .firstOrNull()
                        val tracks = chartCollection?.let { runCatching { browseCollection(it.id, limit) }.getOrNull() }
                        if (!tracks.isNullOrEmpty()) tracks else searchSongs("Biggest hit songs this month", limit)
                    }
                }
                return@withContext windowResults.take(limit)
            }

            // Language-specific Day / Week / Month charts
            val windowQuery = when (window) {
                OnlineChartWindow.DAY -> "Trending $langHint songs today"
                OnlineChartWindow.WEEK -> "Top $langHint songs this week"
                OnlineChartWindow.MONTH -> "Top $langHint hit songs this month"
            }
            val playlistHit = if (window != OnlineChartWindow.DAY) {
                searchCollections(windowQuery, OnlineSearchTab.PLAYLISTS, 2).firstOrNull()
            } else null
            val fromPlaylist = playlistHit?.let { runCatching { browseCollection(it.id, limit) }.getOrNull() }
            val tracks = if (!fromPlaylist.isNullOrEmpty()) fromPlaylist else searchSongs(windowQuery, limit)
            return@withContext tracks.take(limit)
        }

        if (vibe == OnlineVibeFilter.NEW_RELEASES && language == OnlineLanguage.ALL) {
            return@withContext getExploreNewReleases("IN", limit)
        }

        val vibeQuery = when (vibe) {
            OnlineVibeFilter.NEW_RELEASES -> "New $langHint songs releases"
            OnlineVibeFilter.VIRAL -> if (langHint.isBlank()) "Viral hit songs India" else "Viral $langHint songs"
            OnlineVibeFilter.ROMANTIC -> if (langHint.isBlank()) "Romantic Hindi love songs" else "Romantic $langHint songs"
            OnlineVibeFilter.SAD -> if (langHint.isBlank()) "Sad Hindi soulful songs" else "Sad $langHint songs"
            OnlineVibeFilter.PARTY -> if (langHint.isBlank()) "Bollywood party dance hits" else "$langHint party dance songs"
            OnlineVibeFilter.LOFI -> if (langHint.isBlank()) "Hindi lofi chill songs" else "$langHint lofi chill songs"
            OnlineVibeFilter.EVERGREEN_90S -> if (langHint.isBlank()) "90s Bollywood evergreen songs" else "90s $langHint classic songs"
            OnlineVibeFilter.DEVOTIONAL -> if (langHint.isBlank()) "Hindi devotional bhajan songs" else "$langHint devotional songs"
            OnlineVibeFilter.TRENDING -> "Top hits"
        }
        searchSongs(vibeQuery, limit)
    }

    suspend fun getCharts(region: String = "IN", limit: Int = 35): List<MusicItem> = withContext(Dispatchers.IO) {
        val response = postMusic("browse", region = region) {
            put("browseId", "FEmusic_charts")
        }
        val tracks = parseSongItems(response)
        if (tracks.isNotEmpty()) tracks.take(limit) else searchSongs("Top hits $region", limit)
    }

    suspend fun getExploreNewReleases(region: String = "IN", limit: Int = 35): List<MusicItem> =
        withContext(Dispatchers.IO) {
            val response = postMusic("browse", region = region) {
                put("browseId", "FEmusic_explore")
            }
            val tracks = parseSongItems(response)
            if (tracks.isNotEmpty()) tracks.take(limit) else searchSongs("New music releases", limit)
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

        val rawBody = httpClient.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "YouTube Music returned HTTP ${response.code}" }
            response.body.string()
        }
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
        val views = parseViewCountFromParts(parts)
        return toMusicItem(videoId, title, artist, album, durationMs, artwork) to views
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
        val artist = parts.firstOrNull { !isNonArtistPart(it) } ?: "YouTube Music"
        val artwork = upgradeArtworkUrl(
            renderer.o("thumbnailRenderer").o("musicThumbnailRenderer").o("thumbnail").a("thumbnails").best()
        )
        val views = parseViewCountFromParts(parts)
        return toMusicItem(videoId, title, artist, "YouTube Music", 0L, artwork) to views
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

    private fun isNonArtistPart(segment: String): Boolean {
        val lower = segment.lowercase(Locale.ROOT)
        return lower in TYPE_WORDS || DURATION_REGEX.matches(segment) || TALLY_REGEX.matches(segment)
    }

    private fun parseDurationMs(text: String?): Long {
        if (text.isNullOrBlank() || !DURATION_REGEX.matches(text)) return 0L
        val segments = text.split(':').mapNotNull { it.toLongOrNull() }
        return when (segments.size) {
            2 -> (segments[0] * 60L + segments[1]) * 1000L
            3 -> (segments[0] * 3600L + segments[1] * 60L + segments[2]) * 1000L
            else -> 0L
        }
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

    private val DURATION_REGEX = Regex("""^\d{1,2}(:\d{2}){1,2}$""")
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
