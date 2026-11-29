package com.example.ymediaplayer.data

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class OnlineMusicFeed {
    TRENDING,
    LATEST,
    SEARCH_POPULAR
}

/**
 * Read-only client for Audius' public Open Audio catalog.
 *
 * The discovery provider returns signed stream URLs, so the app never needs to
 * proxy or download catalog audio. Tracks remain owned by their creators and
 * are streamed directly by Media3.
 */
class OnlineMusicRepository {
    private val client = OkHttpClient.Builder()
        .cache(null)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    private val discoveryBase = "https://discoveryprovider.audius.co/v1".toHttpUrl()

    suspend fun getTracks(
        query: String = "",
        genre: String? = null,
        feed: OnlineMusicFeed = OnlineMusicFeed.TRENDING,
        limit: Int = 30
    ): Result<List<MusicItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = discoveryBase.newBuilder()
                .addPathSegment("tracks")
                .addPathSegment(
                    when (feed) {
                        OnlineMusicFeed.TRENDING -> "trending"
                        OnlineMusicFeed.LATEST -> "latest"
                        OnlineMusicFeed.SEARCH_POPULAR -> "search"
                    }
                )
                .addQueryParameter("limit", limit.coerceIn(1, 50).toString())
                .apply {
                    if (query.isNotBlank()) addQueryParameter("query", query.trim())
                    if (!genre.isNullOrBlank()) addQueryParameter("genre", genre)
                    if (feed == OnlineMusicFeed.SEARCH_POPULAR) addQueryParameter("sort_method", "popular")
                }
                .build()

            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "AllRounderMediaPlayer/2.8")
                .build()

            client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "Online music service returned ${response.code}" }
                val payload = response.body?.string().orEmpty()
                parseTracks(payload)
            }
        }
    }

    private fun parseTracks(payload: String): List<MusicItem> {
        val data = JSONObject(payload).optJSONArray("data") ?: return emptyList()
        return buildList(data.length()) {
            for (index in 0 until data.length()) {
                val track = data.optJSONObject(index) ?: continue
                val streamUrl = track.optJSONObject("stream")?.optString("url").orEmpty()
                if (streamUrl.isBlank() || !track.optBoolean("is_streamable", true)) continue

                val trackId = track.optLong("track_id", Long.MIN_VALUE)
                if (trackId == Long.MIN_VALUE) continue

                val artist = track.optJSONObject("user")?.optString("name")
                    ?.takeIf { !it.isNullOrBlank() }
                    ?: track.optString("user_id", "Audius creator")
                val title = track.optString("title", "Untitled track").ifBlank { "Untitled track" }
                val artwork = track.optJSONObject("artwork")?.optString("480x480")
                    ?.takeIf { it.startsWith("https://") }

                add(
                    MusicItem(
                        // Keep online IDs away from normal MediaStore IDs while
                        // preserving a stable ID for queue and transition matching.
                        id = -trackId,
                        uri = Uri.parse(streamUrl),
                        title = title,
                        artist = artist,
                        album = "Audius · ${track.optString("genre", "Open Audio")}",
                        albumId = 0L,
                        duration = (track.optLong("duration", 0L) * 1000L).coerceAtLeast(0L),
                        size = 0L,
                        path = "https://audius.co${track.optString("permalink", "")}",
                        artworkUri = artwork?.let(Uri::parse)
                    )
                )
            }
        }
    }
}
