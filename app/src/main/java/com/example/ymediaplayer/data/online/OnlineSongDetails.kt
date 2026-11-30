package com.example.ymediaplayer.data.online

import android.content.Context
import android.media.MediaMetadataRetriever
import com.example.ymediaplayer.data.AppPreferences
import com.example.ymediaplayer.data.MusicItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class SongArtistCredit(
    val name: String,
    val role: String = "Singer",
    val avatarUrl: String? = null
)

data class RichSongDetails(
    val title: String,
    val movieOrAlbum: String = "",
    val releaseDate: String = "",
    val language: String = "",
    val label: String = "",
    val durationMs: Long = 0L,
    val playCountText: String = "",
    val sourceLabel: String = "",
    val artists: List<SongArtistCredit> = emptyList(),
    val artworkUrl: String? = null
)

/**
 * Fetches rich song details (Movie/Album name, Release Date, Label, Language,
 * Play counts, and Singers/Artists with profile DPs) for JioSaavn, YouTube Music,
 * and local audio files.
 */
object OnlineSongDetailsFetcher {
    private val cache = ConcurrentHashMap<String, RichSongDetails>()

    private val httpClient = OkHttpClient.Builder()
        .cache(null)
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun fetch(context: Context, song: MusicItem): RichSongDetails = withContext(Dispatchers.IO) {
        val cacheKey = song.uri.toString()
        cache[cacheKey]?.let { return@withContext it }

        val localPlays = AppPreferences(context).getPlayCount(cacheKey)
        val saavnId = JioSaavnClient.extractTrackId(song.uri)
        val ytVideoId = YouTubeInnertubeClient.extractVideoId(song.uri)

        val details = when {
            saavnId != null -> fetchFromJioSaavn(saavnId, song, localPlays)
            ytVideoId != null -> fetchFromYouTubeMusic(ytVideoId, song, localPlays)
            else -> fetchForLocalSong(context, song, localPlays)
        }

        cache[cacheKey] = details
        details
    }

    private suspend fun fetchFromJioSaavn(
        trackId: String,
        song: MusicItem,
        localPlays: Int
    ): RichSongDetails = coroutineScope {
        val raw = runCatching { JioSaavnClient.fetchRawSongDetailsJson(trackId) }.getOrNull()
        if (raw == null) {
            val credits = enrichArtistAvatars(splitArtistNames(song.artist).map { SongArtistCredit(it) })
            return@coroutineScope RichSongDetails(
                title = song.title,
                movieOrAlbum = song.album.removePrefix("JioSaavn · ").trim(),
                durationMs = song.duration,
                playCountText = if (localPlays > 0) "$localPlays local plays" else "",
                sourceLabel = "JioSaavn · 320kbps AAC",
                artists = credits,
                artworkUrl = song.albumArtUri.toString().takeIf { it.isNotBlank() }
            )
        }
        parseJioSaavnDetails(raw, song, localPlays, "JioSaavn · 320kbps AAC")
    }

    private suspend fun fetchFromYouTubeMusic(
        videoId: String,
        song: MusicItem,
        localPlays: Int
    ): RichSongDetails = coroutineScope {
        val ytMetaDeferred = async { runCatching { fetchYouTubePlayerMeta(videoId) }.getOrNull() }
        val saavnMatchDeferred = async {
            runCatching {
                val primaryArtist = splitArtistNames(song.artist).firstOrNull().orEmpty()
                val candidates = JioSaavnClient.searchTracks("${song.title} $primaryArtist", limit = 4)
                val normTarget = normalizeTitle(song.title)
                val best = candidates.firstOrNull { candidate ->
                    val normCand = normalizeTitle(candidate.title)
                    normCand == normTarget || normCand.contains(normTarget) || normTarget.contains(normCand)
                } ?: candidates.firstOrNull()
                val matchedId = best?.let { JioSaavnClient.extractTrackId(it.uri) }
                matchedId?.let { JioSaavnClient.fetchRawSongDetailsJson(it) }
            }.getOrNull()
        }

        val ytMeta = ytMetaDeferred.await()
        val saavnRaw = saavnMatchDeferred.await()

        if (saavnRaw != null) {
            val base = parseJioSaavnDetails(saavnRaw, song, localPlays, "YouTube Music")
            val release = base.releaseDate.ifBlank { ytMeta?.releaseDate.orEmpty() }
            val album = base.movieOrAlbum.ifBlank {
                song.album.removePrefix("YT Music · ").takeIf { it != "YouTube Music" }.orEmpty()
            }
            val viewsText = ytMeta?.viewCountText?.takeIf { it.isNotBlank() } ?: base.playCountText
            return@coroutineScope base.copy(
                title = song.title,
                movieOrAlbum = album,
                releaseDate = release,
                durationMs = if (song.duration > 0L) song.duration else base.durationMs,
                playCountText = viewsText,
                sourceLabel = "YouTube Music",
                artworkUrl = song.albumArtUri.toString().takeIf { it.isNotBlank() } ?: base.artworkUrl
            )
        }

        val rawArtists = splitArtistNames(song.artist).map { SongArtistCredit(it, "Singer") }
        val enrichedArtists = enrichArtistAvatars(rawArtists)
        val cleanAlbum = song.album.removePrefix("YT Music · ")
            .takeIf { it.isNotBlank() && it != "YouTube Music" && it != "YT Music Radio" }
            ?: ytMeta?.channelOrAlbum.orEmpty()

        RichSongDetails(
            title = song.title,
            movieOrAlbum = cleanAlbum,
            releaseDate = ytMeta?.releaseDate.orEmpty(),
            language = "",
            label = ytMeta?.channelOrAlbum.orEmpty(),
            durationMs = song.duration,
            playCountText = ytMeta?.viewCountText.orEmpty().ifBlank {
                if (localPlays > 0) "$localPlays plays" else ""
            },
            sourceLabel = "YouTube Music",
            artists = enrichedArtists,
            artworkUrl = song.albumArtUri.toString().takeIf { it.isNotBlank() }
        )
    }

    private suspend fun fetchForLocalSong(
        context: Context,
        song: MusicItem,
        localPlays: Int
    ): RichSongDetails {
        var yearOrDate = ""
        var composer = ""
        var albumName = song.album

        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(context, song.uri)
            yearOrDate = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)
                ?.takeIf { it.isNotBlank() }
                ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR).orEmpty()
            composer = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COMPOSER).orEmpty()
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.takeIf { it.isNotBlank() }
                ?.let { albumName = it }
        } catch (_: Throwable) {
        } finally {
            runCatching { mmr.release() }
        }

        val credits = mutableListOf<SongArtistCredit>()
        splitArtistNames(song.artist).forEach { name ->
            credits.add(SongArtistCredit(name, "Singer"))
        }
        splitArtistNames(composer).forEach { name ->
            if (credits.none { it.name.equals(name, ignoreCase = true) }) {
                credits.add(SongArtistCredit(name, "Composer"))
            }
        }
        val enriched = enrichArtistAvatars(credits)

        return RichSongDetails(
            title = song.title,
            movieOrAlbum = albumName,
            releaseDate = formatDateLabel(yearOrDate),
            durationMs = song.duration,
            playCountText = "$localPlays plays",
            sourceLabel = "Local Audio",
            artists = enriched,
            artworkUrl = song.albumArtUri.toString()
        )
    }

    private suspend fun parseJioSaavnDetails(
        raw: JSONObject,
        song: MusicItem,
        localPlays: Int,
        sourceLabel: String
    ): RichSongDetails {
        val moreInfo = raw.optJSONObject("more_info")
        val album = decodeHtml(moreInfo?.optString("album").orEmpty())
            .ifBlank { song.album.removePrefix("JioSaavn · ").trim() }
        val rawDate = moreInfo?.optString("release_date").orEmpty()
            .ifBlank { raw.optString("year").orEmpty() }
        val language = raw.optString("language").replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
        }
        val label = decodeHtml(moreInfo?.optString("label").orEmpty())
        val playCountRaw = raw.optString("play_count").toLongOrNull() ?: 0L
        val playCountText = when {
            playCountRaw > 0L -> "${formatCompactCount(playCountRaw)} streams"
            localPlays > 0 -> "$localPlays plays"
            else -> ""
        }

        val parsedArtists = mutableListOf<SongArtistCredit>()
        val seen = HashSet<String>()
        val artistMap = moreInfo?.optJSONObject("artistMap")
        val artistsArr = artistMap?.optJSONArray("artists")
            ?: artistMap?.optJSONArray("primary_artists")
        if (artistsArr != null) {
            for (i in 0 until artistsArr.length()) {
                val item = artistsArr.optJSONObject(i) ?: continue
                val name = decodeHtml(item.optString("name"))
                if (name.isBlank() || !seen.add(name.lowercase(Locale.ROOT))) continue
                val roleRaw = item.optString("role").ifBlank { "Singer" }
                val role = formatRole(roleRaw)
                val img = item.optString("image")
                    .replace(Regex("50x50|150x150"), "500x500")
                    .replace(Regex("^http://"), "https://")
                    .takeIf { it.startsWith("https://") && !it.contains("artist-default") }
                parsedArtists.add(SongArtistCredit(name = name, role = role, avatarUrl = img))
            }
        }
        if (parsedArtists.isEmpty()) {
            splitArtistNames(song.artist).forEach { parsedArtists.add(SongArtistCredit(it, "Singer")) }
        }
        val enriched = enrichArtistAvatars(parsedArtists.take(8))

        val durationSec = moreInfo?.optString("duration")?.toLongOrNull() ?: 0L
        val art = raw.optString("image")
            .replace(Regex("50x50|150x150"), "500x500")
            .replace(Regex("^http://"), "https://")
            .takeIf { it.startsWith("https://") }

        return RichSongDetails(
            title = song.title,
            movieOrAlbum = album,
            releaseDate = formatDateLabel(rawDate),
            language = language,
            label = label,
            durationMs = if (song.duration > 0L) song.duration else durationSec * 1000L,
            playCountText = playCountText,
            sourceLabel = sourceLabel,
            artists = enriched,
            artworkUrl = song.albumArtUri.toString().takeIf { it.isNotBlank() } ?: art
        )
    }

    private suspend fun enrichArtistAvatars(credits: List<SongArtistCredit>): List<SongArtistCredit> =
        coroutineScope {
            credits.take(6).map { credit ->
                async {
                    if (!credit.avatarUrl.isNullOrBlank()) {
                        return@async credit.copy(avatarUrl = upscaleArtistAvatar(credit.avatarUrl))
                    }
                    val ytAvatar = runCatching {
                        YouTubeInnertubeClient.searchCollections(credit.name, OnlineSearchTab.ARTISTS, 1)
                            .firstOrNull()?.artworkUrl
                    }.getOrNull()
                    if (!ytAvatar.isNullOrBlank()) {
                        return@async credit.copy(avatarUrl = upscaleArtistAvatar(ytAvatar))
                    }

                    val saavnAvatar = runCatching {
                        JioSaavnClient.searchCollections(credit.name, OnlineSearchTab.ARTISTS, 1)
                            .firstOrNull()?.artworkUrl
                    }.getOrNull()
                    credit.copy(avatarUrl = upscaleArtistAvatar(saavnAvatar))
                }
            }.awaitAll()
        }

    internal fun upscaleArtistAvatar(url: String?): String? {
        if (url.isNullOrBlank()) return url
        return url
            .replace(Regex("=w\\d+-h\\d+[^?]*"), "=w544-h544-l90-rj")
            .replace(Regex("=s\\d+(-[a-z0-9-]+)?"), "=s544-c-k-c0x00ffffff-no-rj")
            .replace(Regex("50x50|100x100|150x150|200x200|250x250"), "500x500")
            .replace(Regex("^http://"), "https://")
    }

    private data class YtPlayerMeta(
        val releaseDate: String = "",
        val viewCountText: String = "",
        val channelOrAlbum: String = ""
    )

    private fun fetchYouTubePlayerMeta(videoId: String): YtPlayerMeta? {
        val payload = """
            {
              "context": {
                "client": {
                  "clientName": "WEB_REMIX",
                  "clientVersion": "1.20260707.12.00",
                  "hl": "en",
                  "gl": "IN"
                }
              },
              "videoId": "$videoId"
            }
        """.trimIndent()
        val req = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/player?prettyPrint=false")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Content-Type", "application/json")
            .header("Origin", "https://music.youtube.com")
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", "1.20260707.12.00")
            .build()
        val body = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body.string()
        }
        val root = JSONObject(body)
        val micro = root.optJSONObject("microformat")?.optJSONObject("playerMicroformatRenderer")
        val details = root.optJSONObject("videoDetails")
        val publishDate = micro?.optString("publishDate").orEmpty()
            .ifBlank { micro?.optString("uploadDate").orEmpty() }
        val views = details?.optString("viewCount")?.toLongOrNull() ?: 0L
        val author = details?.optString("author").orEmpty()
            .removeSuffix(" - Topic").trim()
        return YtPlayerMeta(
            releaseDate = formatDateLabel(publishDate),
            viewCountText = if (views > 0L) "${formatCompactCount(views)} views" else "",
            channelOrAlbum = author
        )
    }

    internal fun splitArtistNames(raw: String): List<String> {
        if (raw.isBlank() || raw.equals("<unknown>", ignoreCase = true) || raw.contains("unknown", ignoreCase = true)) {
            return emptyList()
        }
        return raw.split(Regex(",|&|\\bfeat\\b\\.?|\\bft\\b\\.?|\\bx\\b", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinctBy { it.lowercase(Locale.ROOT) }
    }

    internal fun formatRole(role: String): String = when (role.lowercase(Locale.ROOT)) {
        "primary_artists", "singer", "singers" -> "Singer"
        "music" -> "Music"
        "lyricist" -> "Lyrics"
        "starring" -> "Featuring"
        else -> role.replace('_', ' ').replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
        }
    }

    internal fun formatDateLabel(raw: String): String {
        val clean = raw.trim().take(10)
        if (clean.matches(Regex("""\d{4}-\d{2}-\d{2}"""))) {
            return runCatching {
                val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val outFmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
                val parsed = inFmt.parse(clean)
                if (parsed != null) outFmt.format(parsed) else clean
            }.getOrDefault(clean)
        }
        return clean
    }

    internal fun formatCompactCount(count: Long): String = when {
        count >= 1_000_000_000L -> String.format(Locale.US, "%.1fB", count / 1_000_000_000.0).replace(".0B", "B")
        count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1_000_000.0).replace(".0M", "M")
        count >= 1_000L -> String.format(Locale.US, "%.1fK", count / 1_000.0).replace(".0K", "K")
        else -> NumberFormat.getIntegerInstance(Locale.US).format(count)
    }

    private fun normalizeTitle(raw: String): String = raw.lowercase(Locale.ROOT)
        .replace(Regex("\\(.*?\\)|\\[.*?\\]"), "")
        .replace(Regex("[^a-z0-9\\s]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun decodeHtml(raw: String): String {
        if (raw.isBlank() || !raw.contains('&')) return raw
        return android.text.Html.fromHtml(raw, android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim()
    }
}
