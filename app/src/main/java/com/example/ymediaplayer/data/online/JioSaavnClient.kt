package com.example.ymediaplayer.data.online

import android.net.Uri
import android.text.Html
import android.util.Base64
import com.example.ymediaplayer.data.MusicItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

@Serializable
private data class SaavnArtistItem(
    val id: String = "",
    val name: String = ""
)

@Serializable
private data class SaavnArtistMap(
    @SerialName("primary_artists") val primaryArtists: List<SaavnArtistItem> = emptyList(),
    val artists: List<SaavnArtistItem> = emptyList()
)

@Serializable
private data class SaavnMoreInfo(
    val album: String = "",
    val music: String = "",
    @SerialName("encrypted_media_url") val encryptedMediaUrl: String = "",
    val duration: String = "",
    @SerialName("320kbps") val has320: String = "",
    @SerialName("release_date") val releaseDate: String = "",
    val artistMap: SaavnArtistMap = SaavnArtistMap()
) {
    val supports320: Boolean get() = has320.equals("true", ignoreCase = true)
}

@Serializable
private data class SaavnSongItem(
    val id: String = "",
    val title: String = "",
    val image: String = "",
    val perma_url: String = "",
    val year: String = "",
    val language: String = "",
    val type: String = "",
    @SerialName("play_count") val playCount: JsonPrimitive? = null,
    @SerialName("explicit_content") val explicitContent: String = "",
    @SerialName("more_info") val moreInfo: SaavnMoreInfo = SaavnMoreInfo()
) {
    val plays: Long
        get() = playCount?.contentOrNull
            ?.replace(",", "")
            ?.trim()
            ?.toLongOrNull()
            ?: 0L

    val releaseYear: Int
        get() = year.trim().toIntOrNull()
            ?: moreInfo.releaseDate.trim().take(4).toIntOrNull()
            ?: 0

    val releaseSortKey: String
        get() {
            val rd = moreInfo.releaseDate.trim()
            if (rd.length >= 10 && rd[4] == '-') return rd.take(10)
            val yr = releaseYear
            return if (yr > 0) "$yr-01-01" else ""
        }
}

@Serializable
private data class SaavnSearchResponse(
    val results: List<SaavnSongItem> = emptyList()
)

data class SaavnResolvedStream(val url: String, val kbps: Int?)

/**
 * Direct JioSaavn official catalog & 320kbps AAC/MP4 stream client.
 * Supports editorial charts (`Trending Today`, `India Superhits Top 50`, `90s`),
 * song/album/playlist/artist search, collection browsing, and song radio.
 */
object JioSaavnClient {
    const val SCHEME = "jiosaavn"
    private const val API_URL = "https://www.jiosaavn.com/api.php"
    private const val DES_KEY = "38346591"

    private const val PLAYLIST_TRENDING_TODAY = "110858205"
    private const val PLAYLIST_INDIA_SUPERHITS_ALL = "1134548194"
    private const val PLAYLIST_SUPERHITS_TOP_50 = "1134543272"
    private const val PLAYLIST_MOST_SEARCHED_HINDI = "946682072"
    private const val PLAYLIST_LOVE_HINDI = "1139074020"
    private const val PLAYLIST_HINDI_1990S = "1167751266"

    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

    private val httpClient = OkHttpClient.Builder()
        .cache(null)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    fun isJioSaavnUri(uri: Uri?): Boolean = uri?.scheme == SCHEME

    fun extractTrackId(uri: Uri?): String? {
        if (uri?.scheme != SCHEME) return null
        return uri.lastPathSegment?.takeIf { it.isNotBlank() }
    }

    fun buildTrackUri(trackId: String): Uri = Uri.parse("$SCHEME://track/$trackId")

    suspend fun searchTracks(query: String, limit: Int = 35): List<MusicItem> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        val count = limit.coerceIn(1, 50).toString()
        val primary = runCatching {
            val payload = callApi(
                "__call" to "search.getResults",
                "q" to trimmed,
                "p" to "1",
                "n" to count
            )
            parseSearchResultsSortedByViews(payload)
        }.getOrNull()
        if (!primary.isNullOrEmpty()) return@withContext primary.take(limit)

        val fallbackPayload = callApi(
            "__call" to "search.getResults",
            "q" to trimmed,
            "p" to "1",
            "n" to count,
            ctx = "web6dot0"
        )
        parseSearchResultsSortedByViews(fallbackPayload).take(limit)
    }

    private fun sanitizeSongElement(element: JsonElement): JsonElement {
        val obj = element as? JsonObject ?: return element
        val moreRaw = obj["more_info"]
        val fixedMore: JsonElement? = when (moreRaw) {
            is JsonObject -> {
                if (moreRaw["artistMap"] is JsonArray) {
                    JsonObject(moreRaw.toMutableMap().apply { remove("artistMap") })
                } else {
                    moreRaw
                }
            }
            is JsonArray -> JsonObject(emptyMap())
            else -> moreRaw
        }
        return if (fixedMore === moreRaw) {
            obj
        } else {
            JsonObject(obj.toMutableMap().apply {
                if (fixedMore == null) remove("more_info") else put("more_info", fixedMore)
            })
        }
    }

    private fun decodeSearchItemsSafely(payload: String): List<SaavnSongItem> {
        val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return emptyList()
        val array = (root["results"] as? JsonArray) ?: (root["list"] as? JsonArray) ?: return emptyList()
        return array.mapNotNull { elem ->
            runCatching { json.decodeFromJsonElement<SaavnSongItem>(sanitizeSongElement(elem)) }.getOrNull()
        }
    }

    internal fun parseSearchResultsSortedByViews(payload: String): List<MusicItem> =
        decodeSearchItemsSafely(payload)
            .sortedByDescending { it.plays }
            .mapNotNull(::toMusicItem)

    internal fun sortIdsByPlayCountFromSearchJson(payload: String): List<String> =
        decodeSearchItemsSafely(payload)
            .sortedByDescending { it.plays }
            .map { it.id }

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
            val payload = runCatching {
                callApi(
                    "__call" to "search.getResults",
                    "q" to q,
                    "p" to "1",
                    "n" to "6"
                )
            }.getOrNull() ?: continue
            val candidates = decodeSearchItemsSafely(payload).mapNotNull(::toMusicItem)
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

    suspend fun getDiscoveryTracks(
        vibe: OnlineVibeFilter,
        language: OnlineLanguage,
        window: OnlineChartWindow,
        limit: Int = 35
    ): List<MusicItem> = withContext(Dispatchers.IO) {
        val langHint = language.queryHint
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)

        if (vibe == OnlineVibeFilter.TRENDING) {
            return@withContext getFreshTrendingTracks(language, window, currentYear, limit)
        }

        if (vibe == OnlineVibeFilter.NEW_RELEASES) {
            return@withContext getFreshNewReleases(language, currentYear, limit)
        }

        if (vibe == OnlineVibeFilter.EVERGREEN_90S && (language == OnlineLanguage.ALL || language == OnlineLanguage.HINDI)) {
            val hits90s = runCatching { getPlaylistTracks(PLAYLIST_HINDI_1990S, limit) }.getOrDefault(emptyList())
            if (hits90s.isNotEmpty()) return@withContext hits90s
        }

        if (vibe == OnlineVibeFilter.ROMANTIC && (language == OnlineLanguage.ALL || language == OnlineLanguage.HINDI)) {
            val loveSongs = runCatching { getPlaylistTracks(PLAYLIST_LOVE_HINDI, limit) }.getOrDefault(emptyList())
            if (loveSongs.isNotEmpty()) return@withContext loveSongs
        }

        val query = when (vibe) {
            OnlineVibeFilter.NEW_RELEASES -> if (langHint.isBlank()) "New Hindi $currentYear songs" else "New $langHint $currentYear songs"
            OnlineVibeFilter.VIRAL -> if (langHint.isBlank()) "Viral Hindi songs India" else "Viral $langHint songs"
            OnlineVibeFilter.ROMANTIC -> "Romantic $langHint love songs"
            OnlineVibeFilter.SAD -> if (langHint.isBlank()) "Sad Hindi songs Arijit" else "Sad $langHint songs"
            OnlineVibeFilter.PARTY -> if (langHint.isBlank()) "Bollywood party dance hits" else "$langHint party hits"
            OnlineVibeFilter.LOFI -> if (langHint.isBlank()) "Hindi lofi chill songs" else "$langHint lofi chill"
            OnlineVibeFilter.EVERGREEN_90S -> "90s $langHint evergreen songs"
            OnlineVibeFilter.DEVOTIONAL -> if (langHint.isBlank()) "Hindi bhajan devotional songs" else "$langHint devotional songs"
            OnlineVibeFilter.TRENDING -> "Trending songs"
        }
        searchTracks(query, limit)
    }

    private suspend fun getFreshTrendingTracks(
        language: OnlineLanguage,
        window: OnlineChartWindow,
        currentYear: Int,
        limit: Int
    ): List<MusicItem> = coroutineScope {
        val targetMinYear = when (window) {
            OnlineChartWindow.DAY -> currentYear - 1
            OnlineChartWindow.WEEK -> currentYear - 1
            OnlineChartWindow.MONTH -> currentYear - 2
        }
        val langHint = language.queryHint
        val targetLang = language.saavnLang

        if (language == OnlineLanguage.ALL || language == OnlineLanguage.HINDI) {
            val launchDeferred = async {
                if (window == OnlineChartWindow.DAY) {
                    runCatching { fetchLaunchData(targetLang) }.getOrNull()
                } else null
            }
            val primaryId = when (window) {
                OnlineChartWindow.DAY -> PLAYLIST_TRENDING_TODAY
                OnlineChartWindow.WEEK -> if (language == OnlineLanguage.HINDI) PLAYLIST_SUPERHITS_TOP_50 else PLAYLIST_INDIA_SUPERHITS_ALL
                OnlineChartWindow.MONTH -> PLAYLIST_MOST_SEARCHED_HINDI
            }
            val secondaryId = when (window) {
                OnlineChartWindow.DAY -> if (language == OnlineLanguage.HINDI) PLAYLIST_SUPERHITS_TOP_50 else PLAYLIST_INDIA_SUPERHITS_ALL
                OnlineChartWindow.WEEK -> PLAYLIST_TRENDING_TODAY
                OnlineChartWindow.MONTH -> PLAYLIST_INDIA_SUPERHITS_ALL
            }
            val primaryDeferred = async { runCatching { getRawPlaylistItems(primaryId, 60) }.getOrDefault(emptyList()) }
            val secondaryDeferred = async { runCatching { getRawPlaylistItems(secondaryId, 60) }.getOrDefault(emptyList()) }

            val launchSongs = launchDeferred.await()?.let {
                extractLaunchItems(it, "new_trending", targetLang, maxAlbumsToExpand = 4)
            }.orEmpty()
            val primaryItems = primaryDeferred.await()
            val secondaryItems = secondaryDeferred.await()

            val combined = if (window == OnlineChartWindow.DAY) {
                // Prioritize live launch new_trending + Trending Today + Superhits Top 50
                (launchSongs + primaryItems + secondaryItems)
            } else {
                (primaryItems + secondaryItems)
            }.let { list ->
                if (language == OnlineLanguage.HINDI) {
                    list.filter { it.language.isBlank() || it.language.equals("hindi", ignoreCase = true) }
                        .ifEmpty { list }
                } else {
                    list
                }
            }

            val filtered = selectFreshTracks(combined, minYear = targetMinYear, fallbackMinYear = currentYear - 2, limit = limit)
            if (filtered.isNotEmpty()) return@coroutineScope filtered
        }

        // Language-specific Trending (Punjabi, Tamil, Telugu, English, etc.)
        val playlistSearch = when (window) {
            OnlineChartWindow.DAY -> "Trending Today $langHint"
            OnlineChartWindow.WEEK -> "Top 50 $langHint"
            OnlineChartWindow.MONTH -> "$langHint Superhits Top 50"
        }
        val matchedPlaylists = runCatching {
            searchCollections(playlistSearch, OnlineSearchTab.PLAYLISTS, 4)
        }.getOrDefault(emptyList())

        val playlistRaw = matchedPlaylists.take(2).flatMap { pl ->
            runCatching { getRawPlaylistItems(pl.id, 50) }.getOrDefault(emptyList())
        }
        val freshFromPlaylists = selectFreshTracks(
            playlistRaw,
            minYear = targetMinYear,
            fallbackMinYear = currentYear - 2,
            limit = limit
        )
        if (freshFromPlaylists.size >= 8) return@coroutineScope freshFromPlaylists

        val searchRaw = runCatching {
            searchRawTracks("$langHint $currentYear trending", 40)
        }.getOrDefault(emptyList())
        val combined = playlistRaw + searchRaw
        val freshCombined = selectFreshTracks(
            combined,
            minYear = targetMinYear,
            fallbackMinYear = currentYear - 2,
            limit = limit
        )
        if (freshCombined.isNotEmpty()) return@coroutineScope freshCombined

        searchTracks("$langHint $currentYear hits", limit).take(limit)
    }

    private suspend fun getFreshNewReleases(
        language: OnlineLanguage,
        currentYear: Int,
        limit: Int
    ): List<MusicItem> = coroutineScope {
        val targetLang = language.saavnLang
        val langHint = language.queryHint

        val launchRoot = runCatching { fetchLaunchData(targetLang) }.getOrNull()
        val fromLaunch = if (launchRoot != null) {
            extractLaunchItems(launchRoot, "new_albums", targetLang, maxAlbumsToExpand = 6)
        } else {
            emptyList()
        }

        val albumResults = if (language != OnlineLanguage.ALL || fromLaunch.size < limit) {
            val albumQuery = if (langHint.isBlank()) "Latest Hindi $currentYear" else "New $langHint $currentYear"
            val matchedAlbums = runCatching {
                searchCollections(albumQuery, OnlineSearchTab.ALBUMS, 8)
            }.getOrDefault(emptyList())
            matchedAlbums.take(6).map { album ->
                async { runCatching { getRawAlbumItems(album.id, 10) }.getOrDefault(emptyList()) }
            }.awaitAll().flatten()
        } else {
            emptyList()
        }

        val merged = (fromLaunch + albumResults).let { list ->
            if (targetLang != null) {
                list.filter { it.language.isBlank() || it.language.equals(targetLang, ignoreCase = true) }
                    .ifEmpty { list }
            } else {
                list
            }
        }

        val newestFirst = selectNewestReleases(merged, currentYear = currentYear, limit = limit)
        if (newestFirst.isNotEmpty()) return@coroutineScope newestFirst

        // Last-resort search sorted by release date (not all-time views)
        val rawFallback = runCatching {
            searchRawTracks(if (langHint.isBlank()) "New Bollywood $currentYear" else "New $langHint $currentYear", 40)
        }.getOrDefault(emptyList())
        selectNewestReleases(rawFallback, currentYear = currentYear, limit = limit)
    }

    private fun selectFreshRawTracks(
        items: List<SaavnSongItem>,
        minYear: Int,
        fallbackMinYear: Int,
        limit: Int
    ): List<SaavnSongItem> {
        val deduped = items.filter { it.id.isNotBlank() && it.title.isNotBlank() }.distinctBy { it.id }
        val strict = deduped.filter { it.releaseYear >= minYear }
        val chosen = when {
            strict.size >= minOf(10, limit) -> strict
            else -> {
                val relaxed = deduped.filter { it.releaseYear >= fallbackMinYear }
                if (relaxed.isNotEmpty()) relaxed else deduped
            }
        }
        return chosen.take(limit)
    }

    private fun selectFreshTracks(
        items: List<SaavnSongItem>,
        minYear: Int,
        fallbackMinYear: Int,
        limit: Int
    ): List<MusicItem> = selectFreshRawTracks(items, minYear, fallbackMinYear, limit).mapNotNull(::toMusicItem)

    private fun selectNewestRawReleases(
        items: List<SaavnSongItem>,
        currentYear: Int,
        limit: Int
    ): List<SaavnSongItem> {
        val deduped = items.filter { it.id.isNotBlank() && it.title.isNotBlank() }.distinctBy { it.id }
        val recentOnly = deduped.filter { it.releaseYear >= currentYear - 1 }
            .ifEmpty { deduped.filter { it.releaseYear >= currentYear - 2 } }
            .ifEmpty { deduped }
        return recentOnly
            .sortedWith(
                compareByDescending<SaavnSongItem> { it.releaseSortKey }
                    .thenByDescending { it.plays }
            )
            .take(limit)
    }

    private fun selectNewestReleases(
        items: List<SaavnSongItem>,
        currentYear: Int,
        limit: Int
    ): List<MusicItem> = selectNewestRawReleases(items, currentYear, limit).mapNotNull(::toMusicItem)

    internal fun filterTrendingByYearJson(payload: String, minYear: Int, limit: Int = 35): List<String> {
        val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return emptyList()
        val arr = root["list"] as? JsonArray ?: return emptyList()
        val items = arr.mapNotNull { elem ->
            runCatching { json.decodeFromJsonElement(SaavnSongItem.serializer(), elem) }.getOrNull()
        }
        return selectFreshRawTracks(items, minYear = minYear, fallbackMinYear = minYear - 1, limit = limit)
            .map { it.id }
    }

    internal fun sortNewReleasesNewestFirstJson(payload: String, currentYear: Int, limit: Int = 35): List<String> {
        val parsed = json.decodeFromString<SaavnSearchResponse>(payload)
        return selectNewestRawReleases(parsed.results, currentYear = currentYear, limit = limit)
            .map { it.id }
    }

    suspend fun searchCollections(
        query: String,
        tab: OnlineSearchTab,
        limit: Int = 25
    ): List<OnlineCollection> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@withContext emptyList()
        val callName = when (tab) {
            OnlineSearchTab.ALBUMS -> "search.getAlbumResults"
            OnlineSearchTab.PLAYLISTS -> "search.getPlaylistResults"
            OnlineSearchTab.ARTISTS -> "search.getArtistResults"
            OnlineSearchTab.SONGS -> return@withContext emptyList()
        }
        val payload = callApi(
            "__call" to callName,
            "q" to cleanQuery,
            "p" to "1",
            "n" to limit.coerceIn(1, 40).toString()
        )
        val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return@withContext emptyList()
        val results = root["results"]?.jsonArray ?: return@withContext emptyList()
        results.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val id = (obj["id"] ?: obj["artistId"]).str()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = decodeHtml((obj["title"] ?: obj["name"]).str().orEmpty())
            if (title.isBlank()) return@mapNotNull null
            val moreInfo = obj["more_info"]?.o()
            val rawSubtitle = obj["subtitle"].str()?.takeIf { it.isNotBlank() }
            val derivedSubtitle = when (tab) {
                OnlineSearchTab.ALBUMS -> listOfNotNull(
                    moreInfo?.get("music").str()?.takeIf { it.isNotBlank() },
                    obj["year"].str()?.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                OnlineSearchTab.PLAYLISTS -> listOfNotNull(
                    moreInfo?.get("song_count").str()?.takeIf { it.isNotBlank() }?.let { "$it songs" },
                    moreInfo?.get("firstname").str()?.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                OnlineSearchTab.ARTISTS -> obj["role"].str()?.takeIf { it.isNotBlank() }
                    ?: moreInfo?.get("firstname").str()?.takeIf { it.isNotBlank() }
                OnlineSearchTab.SONGS -> null
            }
            val subtitle = decodeHtml(rawSubtitle ?: derivedSubtitle ?: tab.label)
            val artwork = upgradeArtwork(obj["image"].str())
            OnlineCollection(
                id = id,
                title = title,
                subtitle = subtitle.ifBlank { tab.label },
                artworkUrl = artwork,
                source = OnlineMusicSource.JIOSAAVN,
                type = tab
            )
        }.take(limit)
    }

    suspend fun getCollectionTracks(collection: OnlineCollection, limit: Int = 50): List<MusicItem> =
        withContext(Dispatchers.IO) {
            when (collection.type) {
                OnlineSearchTab.PLAYLISTS -> getPlaylistTracks(collection.id, limit)
                OnlineSearchTab.ALBUMS -> getAlbumTracks(collection.id, limit)
                OnlineSearchTab.ARTISTS -> getArtistTopTracks(collection.id, collection.title, limit)
                OnlineSearchTab.SONGS -> emptyList()
            }
        }

    suspend fun getPlaylistTracks(listId: String, limit: Int = 50): List<MusicItem> =
        withContext(Dispatchers.IO) {
            getRawPlaylistItems(listId, limit).mapNotNull(::toMusicItem)
        }

    private suspend fun getAlbumTracks(albumId: String, limit: Int = 50): List<MusicItem> =
        withContext(Dispatchers.IO) {
            getRawAlbumItems(albumId, limit).mapNotNull(::toMusicItem)
        }

    private suspend fun getRawPlaylistItems(listId: String, limit: Int = 60): List<SaavnSongItem> =
        withContext(Dispatchers.IO) {
            val payload = callApi("__call" to "playlist.getDetails", "listid" to listId)
            parseDetailRawSongList(payload, "list", limit)
        }

    private suspend fun getRawAlbumItems(albumId: String, limit: Int = 50): List<SaavnSongItem> =
        withContext(Dispatchers.IO) {
            val payload = callApi("__call" to "content.getAlbumDetails", "albumid" to albumId)
            parseDetailRawSongList(payload, "list", limit)
        }

    private suspend fun searchRawTracks(query: String, limit: Int = 40): List<SaavnSongItem> =
        withContext(Dispatchers.IO) {
            if (query.isBlank()) return@withContext emptyList()
            val payload = callApi(
                "__call" to "search.getResults",
                "q" to query.trim(),
                "p" to "1",
                "n" to limit.coerceIn(1, 50).toString()
            )
            runCatching { json.decodeFromString<SaavnSearchResponse>(payload).results }
                .getOrDefault(emptyList())
        }

    private suspend fun fetchLaunchData(saavnLanguage: String? = null): JsonObject? =
        withContext(Dispatchers.IO) {
            val cookie = if (!saavnLanguage.isNullOrBlank()) {
                "L=$saavnLanguage; explicit_content=1"
            } else {
                "explicit_content=1"
            }
            val payload = callApi(
                params = arrayOf("__call" to "webapi.getLaunchData"),
                ctx = "web6dot0",
                cookie = cookie
            )
            runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull()
        }

    private suspend fun extractLaunchItems(
        launchRoot: JsonObject,
        arrayKey: String,
        targetLang: String?,
        maxAlbumsToExpand: Int
    ): List<SaavnSongItem> = coroutineScope {
        val arr = launchRoot[arrayKey] as? JsonArray ?: return@coroutineScope emptyList()
        val directSongs = mutableListOf<SaavnSongItem>()
        val albumIds = mutableListOf<String>()

        for (elem in arr) {
            val obj = elem as? JsonObject ?: continue
            val type = obj["type"].str().orEmpty().lowercase()
            val lang = obj["language"].str().orEmpty()
            if (targetLang != null && lang.isNotBlank() && !lang.equals(targetLang, ignoreCase = true)) {
                continue
            }
            when (type) {
                "song" -> {
                    runCatching { json.decodeFromJsonElement(SaavnSongItem.serializer(), obj) }
                        .getOrNull()
                        ?.let(directSongs::add)
                }
                "album" -> {
                    obj["id"].str()?.takeIf { it.isNotBlank() }?.let(albumIds::add)
                }
            }
        }

        val expandedAlbumSongs = albumIds.take(maxAlbumsToExpand).map { albumId ->
            async { runCatching { getRawAlbumItems(albumId, 8) }.getOrDefault(emptyList()) }
        }.awaitAll().flatten()

        directSongs + expandedAlbumSongs
    }

    private suspend fun getArtistTopTracks(
        artistId: String,
        artistName: String,
        limit: Int = 50
    ): List<MusicItem> =
        withContext(Dispatchers.IO) {
            val payload = callApi(
                "__call" to "artist.getArtistPageDetails",
                "artistId" to artistId,
                "n_song" to limit.coerceIn(1, 50).toString()
            )
            val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull()
            val topSongsNode = root?.get("topSongs")
            val songsArr = (topSongsNode as? JsonArray)
                ?: (topSongsNode as? JsonObject)?.get("songs") as? JsonArray
            val parsed = songsArr?.mapNotNull { elem ->
                runCatching { json.decodeFromJsonElement(SaavnSongItem.serializer(), elem) }.getOrNull()
                    ?.let(::toMusicItem)
            }?.take(limit).orEmpty()
            if (parsed.isNotEmpty()) parsed
            else if (artistName.isNotBlank()) searchTracks(artistName, limit)
            else emptyList()
        }

    suspend fun getRadioRecommendations(trackId: String, limit: Int = 20): List<MusicItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = callApi("__call" to "reco.getreco", "pid" to trackId)
                val elem = json.parseToJsonElement(payload)
                val arr = elem as? JsonArray ?: (elem as? JsonObject)?.get("songs") as? JsonArray
                    ?: return@runCatching emptyList()
                arr.mapNotNull { item ->
                    runCatching { json.decodeFromJsonElement(SaavnSongItem.serializer(), item) }.getOrNull()
                        ?.let(::toMusicItem)
                }.filter { extractTrackId(it.uri) != trackId }.take(limit)
            }.getOrDefault(emptyList())
        }

    suspend fun fetchRawSongDetailsJson(trackId: String): org.json.JSONObject? = withContext(Dispatchers.IO) {
        val payload = callApi("__call" to "song.getDetails", "pids" to trackId)
        val root = runCatching { org.json.JSONObject(payload) }.getOrNull() ?: return@withContext null
        root.optJSONArray("songs")?.optJSONObject(0)
            ?: root.optJSONObject(trackId)
            ?: root.keys().asSequence().mapNotNull { root.optJSONObject(it) }.firstOrNull()
    }

    suspend fun getStreamUrl(trackId: String): SaavnResolvedStream? = withContext(Dispatchers.IO) {
        val payload = callApi("__call" to "song.getDetails", "pids" to trackId)
        val root = runCatching { json.parseToJsonElement(payload) as? JsonObject }.getOrNull()
            ?: return@withContext null
        val songElement = (root["songs"] as? JsonArray)?.firstOrNull()
            ?: root.values.firstOrNull { it is JsonObject }
            ?: return@withContext null
        val rawSong = runCatching {
            json.decodeFromJsonElement(SaavnSongItem.serializer(), songElement)
        }.getOrNull() ?: return@withContext null

        selectBestStream(
            decryptUrl(rawSong.moreInfo.encryptedMediaUrl),
            rawSong.moreInfo.supports320
        )
    }

    private fun parseDetailRawSongList(payload: String, arrayKey: String, limit: Int): List<SaavnSongItem> {
        val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return emptyList()
        val arr = root[arrayKey] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { elem ->
            runCatching { json.decodeFromJsonElement(SaavnSongItem.serializer(), elem) }.getOrNull()
        }.take(limit)
    }

    private fun toMusicItem(raw: SaavnSongItem): MusicItem? {
        if (raw.id.isBlank() || raw.title.isBlank()) return null
        selectBestStream(
            decryptUrl(raw.moreInfo.encryptedMediaUrl),
            raw.moreInfo.supports320
        )?.let { OnlineStreamResolver.cacheSaavnStream(raw.id, it) }

        val title = decodeHtml(raw.title)
        val artist = raw.moreInfo.artistMap.primaryArtists
            .joinToString(", ") { decodeHtml(it.name) }
            .ifBlank {
                raw.moreInfo.artistMap.artists
                    .joinToString(", ") { decodeHtml(it.name) }
            }
            .ifBlank { decodeHtml(raw.moreInfo.music) }
            .ifBlank { "JioSaavn Artist" }
        val album = decodeHtml(raw.moreInfo.album).ifBlank { "JioSaavn" }
        val durationMs = (raw.moreInfo.duration.toLongOrNull() ?: 0L).coerceAtLeast(0L) * 1000L
        val artwork = upgradeArtwork(raw.image)

        return MusicItem(
            id = stableNegativeId("saavn:${raw.id}"),
            uri = buildTrackUri(raw.id),
            title = title,
            artist = artist,
            album = "JioSaavn · $album",
            albumId = 0L,
            duration = durationMs,
            size = 0L,
            path = raw.perma_url.ifBlank { "https://www.jiosaavn.com/song/${raw.id}" },
            artworkUri = artwork?.let(Uri::parse)
        )
    }

    private fun callApi(
        vararg params: Pair<String, String>,
        ctx: String = "android",
        cookie: String = "explicit_content=1"
    ): String {
        val url = API_URL.toHttpUrl().newBuilder()
            .addQueryParameter("_format", "json")
            .addQueryParameter("_marker", "0")
            .addQueryParameter("api_version", "4")
            .addQueryParameter("ctx", ctx)
            .apply {
                params.forEach { (k, v) -> addQueryParameter(k, v) }
            }
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
            )
            .header("X-Forwarded-For", "49.36.0.1")
            .header("X-Real-IP", "49.36.0.1")
            .header("Accept-Language", "en-IN,en;q=0.9")
            .header("Cookie", cookie)
            .build()

        return httpClient.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "JioSaavn returned HTTP ${response.code}" }
            response.body.string()
        }
    }

    private fun upgradeArtwork(url: String?): String? = url
        ?.replace(Regex("50x50|100x100|150x150|200x200|250x250"), "500x500")
        ?.replace(Regex("^http://"), "https://")
        ?.takeIf { it.startsWith("https://") }

    private fun decryptUrl(encryptedUrl: String): String {
        if (encryptedUrl.isBlank()) return ""
        return runCatching {
            val secretKey = SecretKeySpec(DES_KEY.toByteArray(Charsets.UTF_8), "DES")
            val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey)
            val decodedBytes = Base64.decode(encryptedUrl, Base64.DEFAULT)
            String(cipher.doFinal(decodedBytes), Charsets.UTF_8).trim()
        }.getOrDefault("")
    }

    private fun selectBestStream(decryptedUrl: String, supports320: Boolean): SaavnResolvedStream? {
        if (decryptedUrl.isBlank()) return null
        val secureUrl = decryptedUrl.replace(Regex("^http://"), "https://")
        val rendition = Regex("_(48|96|160|320)\\.(mp4|aac|mp3)(?=[?#]|$)", RegexOption.IGNORE_CASE)
            .find(secureUrl)
            ?: return SaavnResolvedStream(secureUrl, null)

        val offered = rendition.groupValues[1].toIntOrNull()
        if (!supports320) return SaavnResolvedStream(secureUrl, offered)

        val extension = rendition.groupValues[2]
        return SaavnResolvedStream(
            url = secureUrl.replaceRange(rendition.range, "_320.$extension"),
            kbps = 320
        )
    }

    private fun decodeHtml(raw: String): String {
        if (raw.isBlank() || !raw.contains('&')) return raw
        return Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString().trim()
    }

    private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.contentOrNull
    private fun JsonElement?.o(): JsonObject? = this as? JsonObject
}

internal fun stableNegativeId(key: String): Long {
    val hash = key.hashCode().toLong() and 0x7FFFFFFFL
    return -(hash + 100_000L)
}
