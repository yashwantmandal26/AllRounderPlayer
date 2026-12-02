package com.example.ymediaplayer.data

import com.example.ymediaplayer.data.online.JioSaavnClient
import com.example.ymediaplayer.data.online.OnlineChartWindow
import com.example.ymediaplayer.data.online.OnlineCollection
import com.example.ymediaplayer.data.online.OnlineCountry
import com.example.ymediaplayer.data.online.OnlineLanguage
import com.example.ymediaplayer.data.online.OnlineMusicSource
import com.example.ymediaplayer.data.online.OnlineSearchTab
import com.example.ymediaplayer.data.online.OnlineVibeFilter
import com.example.ymediaplayer.data.online.YouTubeInnertubeClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Unified official online music repository backed by:
 * - YouTube Music (Innertube `WEB_REMIX`)
 * - JioSaavn (320kbps AAC + editorial charts)
 */
class OnlineMusicRepository {

    private companion object {
        val discoveryCache = java.util.concurrent.ConcurrentHashMap<String, List<MusicItem>>()
        val searchSongsCache = java.util.concurrent.ConcurrentHashMap<String, List<MusicItem>>()
        val searchCollectionsCache = java.util.concurrent.ConcurrentHashMap<String, List<OnlineCollection>>()
    }

    suspend fun getDiscoveryTracks(
        source: OnlineMusicSource,
        vibe: OnlineVibeFilter,
        language: OnlineLanguage,
        window: OnlineChartWindow,
        limit: Int = 35,
        forceRefresh: Boolean = false,
        country: OnlineCountry = OnlineCountry.INDIA
    ): Result<List<MusicItem>> = withContext(Dispatchers.IO) {
        val cacheKey = "${source.id}|${vibe.id}|${language.id}|${window.id}|${country.code}|$limit"
        if (!forceRefresh) {
            discoveryCache[cacheKey]?.let { cached ->
                if (cached.isNotEmpty()) return@withContext Result.success(cached)
            }
        }
        runCatching {
            val tracks = when {
                source == OnlineMusicSource.YOUTUBE_MUSIC ->
                    YouTubeInnertubeClient.getDiscoveryTracks(vibe, language, window, limit, country)
                // JioSaavn only has India charts; use real YouTube Music regional charts for other countries
                vibe == OnlineVibeFilter.TRENDING && language == OnlineLanguage.ALL && country != OnlineCountry.INDIA ->
                    YouTubeInnertubeClient.getDiscoveryTracks(vibe, language, window, limit, country)
                else ->
                    JioSaavnClient.getDiscoveryTracks(vibe, language, window, limit)
            }
            if (tracks.isNotEmpty()) {
                discoveryCache[cacheKey] = tracks
            }
            tracks
        }
    }

    suspend fun searchSongs(
        source: OnlineMusicSource,
        query: String,
        limit: Int = 35,
        forceRefresh: Boolean = false
    ): Result<List<MusicItem>> = withContext(Dispatchers.IO) {
        val cacheKey = "${source.id}|${query.trim().lowercase()}|$limit"
        if (!forceRefresh) {
            searchSongsCache[cacheKey]?.let { cached ->
                if (cached.isNotEmpty()) return@withContext Result.success(cached)
            }
        }
        runCatching {
            val tracks = when (source) {
                OnlineMusicSource.YOUTUBE_MUSIC -> YouTubeInnertubeClient.searchSongs(query, limit)
                OnlineMusicSource.JIOSAAVN -> JioSaavnClient.searchTracks(query, limit)
            }
            if (tracks.isNotEmpty()) {
                searchSongsCache[cacheKey] = tracks
            }
            tracks
        }
    }

    suspend fun searchCollections(
        source: OnlineMusicSource,
        query: String,
        tab: OnlineSearchTab,
        limit: Int = 25,
        forceRefresh: Boolean = false
    ): Result<List<OnlineCollection>> = withContext(Dispatchers.IO) {
        val cacheKey = "${source.id}|${query.trim().lowercase()}|${tab.id}|$limit"
        if (!forceRefresh) {
            searchCollectionsCache[cacheKey]?.let { cached ->
                if (cached.isNotEmpty()) return@withContext Result.success(cached)
            }
        }
        runCatching {
            val cols = when (source) {
                OnlineMusicSource.YOUTUBE_MUSIC -> YouTubeInnertubeClient.searchCollections(query, tab, limit)
                OnlineMusicSource.JIOSAAVN -> JioSaavnClient.searchCollections(query, tab, limit)
            }
            if (cols.isNotEmpty()) {
                searchCollectionsCache[cacheKey] = cols
            }
            cols
        }
    }

    suspend fun getCollectionTracks(collection: OnlineCollection, limit: Int = 50): Result<List<MusicItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (collection.source) {
                    OnlineMusicSource.YOUTUBE_MUSIC ->
                        YouTubeInnertubeClient.browseCollection(collection.id, limit, collection.artworkUrl)
                    OnlineMusicSource.JIOSAAVN -> JioSaavnClient.getCollectionTracks(collection, limit)
                }
            }
        }

    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        YouTubeInnertubeClient.getSearchSuggestions(query)
    }

    suspend fun getSongRadio(song: MusicItem, limit: Int = 20): Result<List<MusicItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val ytId = YouTubeInnertubeClient.extractVideoId(song.uri)
                if (ytId != null) {
                    return@runCatching YouTubeInnertubeClient.getRadioQueue(ytId, limit)
                }
                val saavnId = JioSaavnClient.extractTrackId(song.uri)
                if (saavnId != null) {
                    return@runCatching JioSaavnClient.getRadioRecommendations(saavnId, limit)
                }
                emptyList()
            }
        }
}
