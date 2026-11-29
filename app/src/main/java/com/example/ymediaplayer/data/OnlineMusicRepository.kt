package com.example.ymediaplayer.data

import com.example.ymediaplayer.data.online.JioSaavnClient
import com.example.ymediaplayer.data.online.OnlineChartWindow
import com.example.ymediaplayer.data.online.OnlineCollection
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

    suspend fun getDiscoveryTracks(
        source: OnlineMusicSource,
        vibe: OnlineVibeFilter,
        language: OnlineLanguage,
        window: OnlineChartWindow,
        limit: Int = 35
    ): Result<List<MusicItem>> = withContext(Dispatchers.IO) {
        runCatching {
            when (source) {
                OnlineMusicSource.YOUTUBE_MUSIC ->
                    YouTubeInnertubeClient.getDiscoveryTracks(vibe, language, window, limit)
                OnlineMusicSource.JIOSAAVN ->
                    JioSaavnClient.getDiscoveryTracks(vibe, language, window, limit)
            }
        }
    }

    suspend fun searchSongs(
        source: OnlineMusicSource,
        query: String,
        limit: Int = 35
    ): Result<List<MusicItem>> = withContext(Dispatchers.IO) {
        runCatching {
            when (source) {
                OnlineMusicSource.YOUTUBE_MUSIC -> YouTubeInnertubeClient.searchSongs(query, limit)
                OnlineMusicSource.JIOSAAVN -> JioSaavnClient.searchTracks(query, limit)
            }
        }
    }

    suspend fun searchCollections(
        source: OnlineMusicSource,
        query: String,
        tab: OnlineSearchTab,
        limit: Int = 25
    ): Result<List<OnlineCollection>> = withContext(Dispatchers.IO) {
        runCatching {
            when (source) {
                OnlineMusicSource.YOUTUBE_MUSIC -> YouTubeInnertubeClient.searchCollections(query, tab, limit)
                OnlineMusicSource.JIOSAAVN -> JioSaavnClient.searchCollections(query, tab, limit)
            }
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
