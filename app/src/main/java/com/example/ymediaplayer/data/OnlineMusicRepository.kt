package com.example.ymediaplayer.data

import android.content.Context
import com.example.ymediaplayer.YMediaApplication
import com.example.ymediaplayer.data.online.JioSaavnClient
import com.example.ymediaplayer.data.online.OnlineChartWindow
import com.example.ymediaplayer.data.online.OnlineCollection
import com.example.ymediaplayer.data.online.OnlineCountry
import com.example.ymediaplayer.data.online.OnlineLanguage
import com.example.ymediaplayer.data.online.OnlineMusicSource
import com.example.ymediaplayer.data.online.OnlineSearchTab
import com.example.ymediaplayer.data.online.OnlineVibeFilter
import com.example.ymediaplayer.data.online.PagedChartResult
import com.example.ymediaplayer.data.online.SpotifyChartsClient
import com.example.ymediaplayer.data.online.YouTubeInnertubeClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import kotlinx.coroutines.withContext

/**
 * Unified official online music repository backed by:
 * - YouTube Music (Innertube `WEB_REMIX`)
 * - JioSaavn (320kbps AAC + editorial charts)
 */
class OnlineMusicRepository {

    data class DiscoveryPageResult(
        val tracks: List<MusicItem>,
        val nextChartOffset: Int,
        val nextExtraPage: Int,
        val hasMore: Boolean,
        val chartRanks: Map<String, Int> = emptyMap()
    )

    private data class CachedPage(val timestamp: Long, val page: DiscoveryPageResult) {
        fun isFresh() = System.currentTimeMillis() - timestamp in 0 until DISCOVERY_TTL_MS
    }

    private companion object {
        const val DISCOVERY_TTL_MS = 30 * 60 * 1000L
        const val MAX_DISK_CHARTS = 32
        val chartPreferences by lazy {
            YMediaApplication.instance.getSharedPreferences("online_discovery_v1", Context.MODE_PRIVATE)
        }
        val discoveryCache = java.util.concurrent.ConcurrentHashMap<String, List<MusicItem>>()
        val discoveryPageCache = java.util.concurrent.ConcurrentHashMap<String, CachedPage>()
        val discoveryRefreshLocks = java.util.concurrent.ConcurrentHashMap<String, Mutex>()
        val searchSongsCache = java.util.concurrent.ConcurrentHashMap<String, List<MusicItem>>()
        val searchCollectionsCache = java.util.concurrent.ConcurrentHashMap<String, List<OnlineCollection>>()
    }

    private fun normalizeDedupKey(song: MusicItem): String =
        "${song.title.trim().lowercase()}|${song.artist.substringBefore(',').trim().lowercase()}"

    private fun filterUnseen(candidates: List<MusicItem>, existing: List<MusicItem>): List<MusicItem> {
        val seenUris = existing.mapTo(HashSet()) { it.uri.toString() }
        val seenNames = existing.mapTo(HashSet()) { normalizeDedupKey(it) }
        val out = mutableListOf<MusicItem>()
        for (item in candidates) {
            val u = item.uri.toString()
            val n = normalizeDedupKey(item)
            if (seenUris.add(u) && seenNames.add(n)) {
                out.add(item)
            }
        }
        return out
    }

    private fun readChart(key: String): CachedPage? = runCatching {
        val saved = JSONObject(chartPreferences.getString(key, null) ?: return null)
        val tracks = OnlineTrackStoreCodec.decode(saved.getString("tracks"))
            .filter { OnlineTrackStoreCodec.isOnlineTrackUriString(it.uriStr) }
            .map(OnlineTrackStoreCodec::toMusicItem)
            .distinctBy { it.uri }
        val savedRanks = saved.optJSONObject("ranks")
        val ranks = savedRanks?.let { json ->
            json.keys().asSequence().associateWith(json::getInt)
        }.orEmpty()
        if (tracks.isEmpty()) return null
        CachedPage(saved.getLong("time"), DiscoveryPageResult(
            tracks = tracks,
            nextChartOffset = saved.getInt("chartOffset"),
            nextExtraPage = saved.getInt("extraPage"),
            hasMore = saved.getBoolean("hasMore"),
            chartRanks = ranks
        ))
    }.getOrNull()

    private fun saveChart(key: String, cached: CachedPage) {
        runCatching {
            val page = cached.page
            val records = page.tracks.map(OnlineTrackStoreCodec::fromMusicItem)
                .filter { OnlineTrackStoreCodec.isOnlineTrackUriString(it.uriStr) }
            if (records.isEmpty()) return
            synchronized(chartPreferences) {
                val saved = JSONObject()
                    .put("time", cached.timestamp)
                    .put("tracks", OnlineTrackStoreCodec.encode(records))
                    .put("chartOffset", page.nextChartOffset)
                    .put("extraPage", page.nextExtraPage)
                    .put("hasMore", page.hasMore)
                    .put("ranks", JSONObject(page.chartRanks))
                val editor = chartPreferences.edit().putString(key, saved.toString())
                chartPreferences.all.entries
                    .filter { it.key != key }
                    .sortedByDescending { runCatching { JSONObject(it.value as String).getLong("time") }.getOrDefault(0L) }
                    .drop(MAX_DISK_CHARTS - 1)
                    .forEach { editor.remove(it.key) }
                editor.apply()
            }
        }
    }

    suspend fun getDiscoveryPage(
        source: OnlineMusicSource,
        vibe: OnlineVibeFilter,
        language: OnlineLanguage,
        window: OnlineChartWindow,
        pageSize: Int = 25,
        forceRefresh: Boolean = false,
        country: OnlineCountry = OnlineCountry.INDIA,
        onPreview: suspend (DiscoveryPageResult) -> Unit = {}
    ): Result<DiscoveryPageResult> = withContext(Dispatchers.IO) {
        val cacheKey = "${source.id}|${vibe.id}|${language.id}|${window.id}|${country.code}|$pageSize"
        val persistChart = vibe == OnlineVibeFilter.TRENDING
        val initialCache = discoveryPageCache[cacheKey] ?: if (persistChart) readChart(cacheKey) else null
        if (initialCache != null) {
            if (!forceRefresh && initialCache.isFresh()) return@withContext Result.success(initialCache.page)
            onPreview(initialCache.page)
        }

        val refreshLock = discoveryRefreshLocks.computeIfAbsent(cacheKey) { Mutex() }
        refreshLock.withLock {
            val latest = discoveryPageCache[cacheKey]
            if (latest?.isFresh() == true && latest !== initialCache) return@withLock Result.success(latest.page)

            val refreshed = fetchDiscoveryPage(source, vibe, language, window, pageSize, forceRefresh, country) { page ->
                if (initialCache == null) onPreview(DiscoveryPageResult(page.tracks, -1, 0, false, page.chartRanks))
            }
            currentCoroutineContext().ensureActive()
            val page = refreshed.getOrNull()
            if (page != null && page.tracks.isNotEmpty()) {
                val savedPage = page.copy(tracks = page.tracks.distinctBy { it.uri })
                val cached = CachedPage(System.currentTimeMillis(), savedPage)
                discoveryPageCache[cacheKey] = cached
                if (persistChart) saveChart(cacheKey, cached)
                Result.success(savedPage)
            } else {
                val previous = latest ?: initialCache
                if (previous != null) Result.success(previous.page)
                else Result.failure(refreshed.exceptionOrNull() ?: IllegalStateException("No tracks are available right now"))
            }
        }
    }

    private suspend fun fetchDiscoveryPage(
        source: OnlineMusicSource,
        vibe: OnlineVibeFilter,
        language: OnlineLanguage,
        window: OnlineChartWindow,
        pageSize: Int,
        forceRefresh: Boolean,
        country: OnlineCountry,
        onProgress: suspend (PagedChartResult) -> Unit
    ): Result<DiscoveryPageResult> = runCatching {
        val isRealSpotifyTrending = vibe == OnlineVibeFilter.TRENDING &&
            language == OnlineLanguage.ALL &&
            (window == OnlineChartWindow.DAY || window == OnlineChartWindow.WEEK) &&
            country != OnlineCountry.IRAN

        val result = if (isRealSpotifyTrending) {
            val primaryPage = runCatching {
                SpotifyChartsClient.resolveTrendingPage(
                    source = source,
                    country = country,
                    window = window,
                    offset = 0,
                    pageSize = pageSize,
                    forceRefresh = forceRefresh,
                    onProgress = onProgress
                )
            }.getOrNull()
            currentCoroutineContext().ensureActive()

            val minAcceptable = if (country == OnlineCountry.INDIA) 5 else minOf(pageSize, 10)
            if (primaryPage != null && primaryPage.tracks.size >= minAcceptable) {
                DiscoveryPageResult(
                    tracks = primaryPage.tracks,
                    nextChartOffset = if (primaryPage.hasMoreSeeds) primaryPage.nextOffset else -1,
                    nextExtraPage = 0,
                    hasMore = true,
                    chartRanks = primaryPage.chartRanks
                )
            } else if (source == OnlineMusicSource.JIOSAAVN) {
                // Failover to YouTube Music if JioSaavn has network/catalog issues or lacks regional tracks
                val ytmPage = runCatching {
                    SpotifyChartsClient.resolveTrendingPage(
                        source = OnlineMusicSource.YOUTUBE_MUSIC,
                        country = country,
                        window = window,
                        offset = 0,
                        pageSize = pageSize
                    )
                }.getOrNull()
                if (ytmPage != null && ytmPage.tracks.size >= 5) {
                    DiscoveryPageResult(
                        tracks = ytmPage.tracks,
                        nextChartOffset = if (ytmPage.hasMoreSeeds) ytmPage.nextOffset else -1,
                        nextExtraPage = 0,
                        hasMore = true,
                        chartRanks = ytmPage.chartRanks
                    )
                } else {
                    val fallback = YouTubeInnertubeClient.getDiscoveryTracks(vibe, language, window, pageSize, country)
                        .ifEmpty { primaryPage?.tracks.orEmpty() }
                    DiscoveryPageResult(fallback, nextChartOffset = -1, nextExtraPage = 0, hasMore = fallback.isNotEmpty())
                }
            } else {
                val fallback = YouTubeInnertubeClient.getDiscoveryTracks(vibe, language, window, pageSize, country)
                    .ifEmpty { primaryPage?.tracks.orEmpty() }
                DiscoveryPageResult(fallback, nextChartOffset = -1, nextExtraPage = 0, hasMore = fallback.isNotEmpty())
            }
        } else {
            val tracks = fetchNativeDiscoveryWithFailover(source, vibe, language, window, pageSize, country)
            DiscoveryPageResult(
                tracks = tracks,
                nextChartOffset = -1,
                nextExtraPage = 0,
                hasMore = tracks.isNotEmpty()
            )
        }
        result
    }

    suspend fun loadMoreDiscoveryTracks(
        source: OnlineMusicSource,
        vibe: OnlineVibeFilter,
        language: OnlineLanguage,
        window: OnlineChartWindow,
        country: OnlineCountry,
        existingTracks: List<MusicItem>,
        nextChartOffset: Int,
        nextExtraPage: Int,
        pageSize: Int = 25
    ): Result<DiscoveryPageResult> = withContext(Dispatchers.IO) {
        runCatching {
            val isRealSpotifyTrending = vibe == OnlineVibeFilter.TRENDING &&
                language == OnlineLanguage.ALL &&
                (window == OnlineChartWindow.DAY || window == OnlineChartWindow.WEEK) &&
                country != OnlineCountry.IRAN

            if (isRealSpotifyTrending && nextChartOffset >= 0) {
                var cursor = nextChartOffset
                for (attempt in 0 until 2) {
                    val page = runCatching {
                        SpotifyChartsClient.resolveTrendingPage(
                            source = source,
                            country = country,
                            window = window,
                            offset = cursor,
                            pageSize = pageSize
                        )
                    }.getOrNull()

                    val chosenPage = if (page != null && page.tracks.size >= 4) {
                        page
                    } else if (source == OnlineMusicSource.JIOSAAVN) {
                        runCatching {
                            SpotifyChartsClient.resolveTrendingPage(
                                source = OnlineMusicSource.YOUTUBE_MUSIC,
                                country = country,
                                window = window,
                                offset = cursor,
                                pageSize = pageSize
                            )
                        }.getOrNull() ?: page
                    } else {
                        page
                    } ?: break

                    val fresh = filterUnseen(chosenPage.tracks, existingTracks)
                    if (fresh.isNotEmpty() || !chosenPage.hasMoreSeeds) {
                        return@runCatching DiscoveryPageResult(
                            tracks = fresh,
                            nextChartOffset = if (chosenPage.hasMoreSeeds) chosenPage.nextOffset else -1,
                            nextExtraPage = nextExtraPage,
                            hasMore = true,
                            chartRanks = chosenPage.chartRanks
                        )
                    }
                    cursor = chosenPage.nextOffset
                }
            }

            if (vibe == OnlineVibeFilter.TRENDING && language == OnlineLanguage.ALL) {
                val extra = YouTubeInnertubeClient.getExtraTrendingPage(
                    country = country,
                    window = window,
                    pageIndex = nextExtraPage,
                    limit = pageSize
                )
                val fresh = filterUnseen(extra, existingTracks)
                return@runCatching DiscoveryPageResult(
                    tracks = fresh,
                    nextChartOffset = -1,
                    nextExtraPage = nextExtraPage + 1,
                    hasMore = extra.isNotEmpty() && nextExtraPage < 6
                )
            }

            // For non-Trending vibes or regional language tabs, fetch an expanded batch & return unseen items
            val expandedLimit = (existingTracks.size + pageSize + 15).coerceAtMost(120)
            if (expandedLimit <= existingTracks.size) {
                return@runCatching DiscoveryPageResult(emptyList(), -1, nextExtraPage + 1, hasMore = false)
            }
            val expanded = fetchNativeDiscoveryWithFailover(source, vibe, language, window, expandedLimit, country)
            val fresh = filterUnseen(expanded, existingTracks)
            DiscoveryPageResult(
                tracks = fresh,
                nextChartOffset = -1,
                nextExtraPage = nextExtraPage + 1,
                hasMore = fresh.isNotEmpty() && expandedLimit < 120
            )
        }
    }

    private suspend fun fetchNativeDiscoveryWithFailover(
        source: OnlineMusicSource,
        vibe: OnlineVibeFilter,
        language: OnlineLanguage,
        window: OnlineChartWindow,
        limit: Int,
        country: OnlineCountry
    ): List<MusicItem> {
        val useYtmDirectly = source == OnlineMusicSource.YOUTUBE_MUSIC ||
            (vibe == OnlineVibeFilter.TRENDING && language == OnlineLanguage.ALL && country != OnlineCountry.INDIA)
        if (useYtmDirectly) {
            return YouTubeInnertubeClient.getDiscoveryTracks(vibe, language, window, limit, country)
        }
        val saavnTracks = runCatching {
            JioSaavnClient.getDiscoveryTracks(vibe, language, window, limit)
        }.getOrDefault(emptyList())
        if (saavnTracks.isNotEmpty()) return saavnTracks
        // Failover to YouTube Music if JioSaavn fails or returns empty
        return YouTubeInnertubeClient.getDiscoveryTracks(vibe, language, window, limit, country)
    }

    suspend fun getDiscoveryTracks(
        source: OnlineMusicSource,
        vibe: OnlineVibeFilter,
        language: OnlineLanguage,
        window: OnlineChartWindow,
        limit: Int = 35,
        forceRefresh: Boolean = false,
        country: OnlineCountry = OnlineCountry.INDIA
    ): Result<List<MusicItem>> = getDiscoveryPage(
        source = source,
        vibe = vibe,
        language = language,
        window = window,
        pageSize = limit,
        forceRefresh = forceRefresh,
        country = country
    ).map { it.tracks }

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
                OnlineMusicSource.JIOSAAVN -> runCatching {
                    JioSaavnClient.searchTracks(query, limit)
                }.getOrDefault(emptyList()).ifEmpty {
                    YouTubeInnertubeClient.searchSongs(query, limit)
                }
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
                OnlineMusicSource.JIOSAAVN -> runCatching {
                    JioSaavnClient.searchCollections(query, tab, limit)
                }.getOrDefault(emptyList()).ifEmpty {
                    YouTubeInnertubeClient.searchCollections(query, tab, limit)
                }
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
