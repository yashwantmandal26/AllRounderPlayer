package com.example.ymediaplayer.data.online

import android.net.Uri
import android.text.Html
import android.util.Base64
import com.example.ymediaplayer.data.MusicItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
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
    private const val PLAYLIST_SUPERHITS_TOP_50 = "1134543272"
    private const val PLAYLIST_MOST_SEARCHED_HINDI = "946682072"
    private const val PLAYLIST_LOVE_HINDI = "1139074020"
    private const val PLAYLIST_HINDI_1990S = "1167751266"

    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
        explicitNulls = false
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
        if (query.isBlank()) return@withContext emptyList()
        val payload = callApi(
            "__call" to "search.getResults",
            "q" to query.trim(),
            "p" to "1",
            "n" to limit.coerceIn(1, 50).toString()
        )
        parseSearchResultsSortedByViews(payload)
    }

    internal fun parseSearchResultsSortedByViews(payload: String): List<MusicItem> {
        val parsed = json.decodeFromString<SaavnSearchResponse>(payload)
        return parsed.results
            .sortedByDescending { it.plays }
            .mapNotNull(::toMusicItem)
    }

    internal fun sortIdsByPlayCountFromSearchJson(payload: String): List<String> {
        val parsed = json.decodeFromString<SaavnSearchResponse>(payload)
        return parsed.results
            .sortedByDescending { it.plays }
            .map { it.id }
    }

    suspend fun getDiscoveryTracks(
        vibe: OnlineVibeFilter,
        language: OnlineLanguage,
        window: OnlineChartWindow,
        limit: Int = 35
    ): List<MusicItem> = withContext(Dispatchers.IO) {
        val langHint = language.queryHint

        if (vibe == OnlineVibeFilter.TRENDING) {
            if (language == OnlineLanguage.ALL || language == OnlineLanguage.HINDI) {
                val playlistId = when (window) {
                    OnlineChartWindow.DAY -> PLAYLIST_TRENDING_TODAY
                    OnlineChartWindow.WEEK -> PLAYLIST_SUPERHITS_TOP_50
                    OnlineChartWindow.MONTH -> PLAYLIST_MOST_SEARCHED_HINDI
                }
                val chartSongs = runCatching { getPlaylistTracks(playlistId, limit) }.getOrDefault(emptyList())
                if (chartSongs.isNotEmpty()) return@withContext chartSongs.take(limit)
            }

            val playlistSearch = when (window) {
                OnlineChartWindow.DAY -> "Trending Today $langHint"
                OnlineChartWindow.WEEK -> "Top 50 $langHint Weekly"
                OnlineChartWindow.MONTH -> "Top $langHint Hits"
            }
            val matchedPlaylist = runCatching {
                searchCollections(playlistSearch, OnlineSearchTab.PLAYLISTS, 3).firstOrNull()
            }.getOrNull()
            if (matchedPlaylist != null) {
                val plSongs = runCatching { getPlaylistTracks(matchedPlaylist.id, limit) }.getOrDefault(emptyList())
                if (plSongs.isNotEmpty()) return@withContext plSongs.take(limit)
            }
            return@withContext searchTracks("$langHint top trending hits", limit).take(limit)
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
            OnlineVibeFilter.NEW_RELEASES -> if (langHint.isBlank()) "New Hindi Bollywood songs" else "New $langHint songs"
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
            val payload = callApi("__call" to "playlist.getDetails", "listid" to listId)
            parseDetailSongList(payload, "list", limit)
        }

    private suspend fun getAlbumTracks(albumId: String, limit: Int = 50): List<MusicItem> =
        withContext(Dispatchers.IO) {
            val payload = callApi("__call" to "content.getAlbumDetails", "albumid" to albumId)
            parseDetailSongList(payload, "list", limit)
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

    private fun parseDetailSongList(payload: String, arrayKey: String, limit: Int): List<MusicItem> {
        val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return emptyList()
        val arr = root[arrayKey] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { elem ->
            runCatching { json.decodeFromJsonElement(SaavnSongItem.serializer(), elem) }.getOrNull()
                ?.let(::toMusicItem)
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

    private fun callApi(vararg params: Pair<String, String>): String {
        val url = API_URL.toHttpUrl().newBuilder()
            .addQueryParameter("_format", "json")
            .addQueryParameter("_marker", "0")
            .addQueryParameter("api_version", "4")
            .addQueryParameter("ctx", "android")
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
            .header("Cookie", "explicit_content=1")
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
