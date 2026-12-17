package com.example.ymediaplayer.mycinema.data

import android.content.Context
import com.example.ymediaplayer.YMediaApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

class MyCinemaRepository(
    private val tmdbClient: TmdbApiClient = TmdbApiClient(),
    private val scraperClient: TorrentScraperClient = TorrentScraperClient()
) {
    companion object {
        private const val CACHE_TTL_MS = 6 * 60 * 60 * 1000L // 6 hours cache TTL

        private data class CachedFeed(val timestamp: Long, val items: List<TmdbItem>) {
            fun isFresh(now: Long) = now - timestamp in 0 until CACHE_TTL_MS
        }

        private val feedCache = ConcurrentHashMap<CinemaFeed, CachedFeed>()

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        private fun getDiskCache(feed: CinemaFeed): CachedFeed? {
            return try {
                val prefs = YMediaApplication.instance.getSharedPreferences("tmdb_feed_cache", Context.MODE_PRIVATE)
                val key = feed.cacheKey
                val timestamp = prefs.getLong("time_$key", 0L)
                if (timestamp > 0L) {
                    val raw = prefs.getString("data_$key", null) ?: return null
                    CachedFeed(timestamp, json.decodeFromString(ListSerializer(TmdbItem.serializer()), raw))
                } else null
            } catch (_: Exception) { null }
        }

        private fun saveDiskCache(section: CinemaFeed, feed: CachedFeed) {
            try {
                val prefs = YMediaApplication.instance.getSharedPreferences("tmdb_feed_cache", Context.MODE_PRIVATE)
                val key = section.cacheKey
                val raw = json.encodeToString(ListSerializer(TmdbItem.serializer()), feed.items)
                prefs.edit().putLong("time_$key", feed.timestamp).putString("data_$key", raw).apply()
            } catch (_: Exception) {}
        }

        fun preloadDiskCache() {
            for (key in CinemaFeed.entries) {
                if (feedCache[key] == null) {
                    getDiskCache(key)?.let { feedCache.putIfAbsent(key, it) }
                }
            }
        }

        private fun eligibleFeedItems(key: CinemaFeed, items: List<TmdbItem>): List<TmdbItem> {
            val today = currentCinemaDateIso()
            return when (key) {
                CinemaFeed.RECENT -> items.recentReleases(cinemaDateIso(-RECENT_RELEASE_LOOKBACK_DAYS), today)
                CinemaFeed.UPCOMING -> items.upcomingReleases(today)
                else -> items.releasedTitles(today)
            }
        }
    }

    suspend fun search(query: String): List<TmdbItem> = tmdbClient.searchMulti(query)

    suspend fun fetchTitleLogo(type: String, tmdbId: Int): String? = tmdbClient.fetchTitleLogo(type, tmdbId)

    internal fun cachedFeed(section: CinemaFeed): List<TmdbItem> =
        eligibleFeedItems(section, feedCache[section]?.items.orEmpty())

    suspend fun hydrateFeedCachesFromDisk() = withContext(Dispatchers.IO) { preloadDiskCache() }

    internal suspend fun browse(request: CinemaBrowse, next: Map<String, Int>? = null): CinemaPage =
        tmdbClient.browse(request, next)

    internal suspend fun getFeed(section: CinemaFeed, forceRefresh: Boolean): List<TmdbItem> {
        val now = System.currentTimeMillis()
        val cached = feedCache[section]
        if (!forceRefresh && cached?.isFresh(now) == true) {
            val eligible = eligibleFeedItems(section, cached.items)
            if (eligible.isNotEmpty() || cached.items.isEmpty()) return eligible
        }

        val items = when (section) {
            CinemaFeed.RECENT -> tmdbClient.fetchRecentlyReleased(cinemaDateIso(-RECENT_RELEASE_LOOKBACK_DAYS), currentCinemaDateIso())
            CinemaFeed.MOVIES -> tmdbClient.fetchTrending(isSeries = false)
            CinemaFeed.SERIES -> tmdbClient.fetchTrending(isSeries = true)
            CinemaFeed.INDIA -> tmdbClient.fetchPopularIndianMovies()
            CinemaFeed.UPCOMING -> tmdbClient.fetchUpcomingMovies()
        }
        val feed = CachedFeed(System.currentTimeMillis(), eligibleFeedItems(section, items))
        feedCache[section] = feed
        withContext(Dispatchers.IO) { saveDiskCache(section, feed) }
        return feed.items
    }

    fun getSourcesFlow(item: TmdbItem): Flow<List<TorrentSource>> = flow {
        val imdbId = tmdbClient.getImdbIdForTmdb(item.isSeries, item.id)
        if (imdbId.isBlank()) {
            emit(emptyList())
            return@flow
        }

        scraperClient.searchSourcesFlow(
            imdbId = imdbId,
            fallbackTitle = item.baseDisplayName,
            isSeries = item.isSeries,
            season = item.selectedSeason,
            episode = item.selectedEpisode
        ).collect { emit(filterMovieSources(item, it)) }
    }

    suspend fun getSources(item: TmdbItem): List<TorrentSource> = withContext(Dispatchers.IO) {
        val imdbId = tmdbClient.getImdbIdForTmdb(item.isSeries, item.id)
        if (imdbId.isBlank()) return@withContext emptyList()

        scraperClient.fetchAllSources(
            imdbId = imdbId,
            fallbackTitle = item.baseDisplayName,
            isSeries = item.isSeries,
            season = item.selectedSeason,
            episode = item.selectedEpisode
        ).let { filterMovieSources(item, it) }
    }

    private fun filterMovieSources(item: TmdbItem, sources: List<TorrentSource>): List<TorrentSource> =
        if (item.isSeries) sources else sources.filter { source ->
            item.matchesTorrentMovie(source.title) || source.fileNameHint?.let(item::matchesTorrentMovie) == true
        }

    private val extendedInfoCache = ConcurrentHashMap<String, CinemaExtendedInfo>()

    suspend fun getCinemaExtendedInfo(item: TmdbItem): CinemaExtendedInfo {
        val cacheKey = "${if (item.isSeries) "tv" else "movie"}_${item.id}"
        extendedInfoCache[cacheKey]?.let { return it }

        val info = tmdbClient.fetchCinemaExtendedInfo(item.isSeries, item.id)
        if (info != CinemaExtendedInfo()) extendedInfoCache[cacheKey] = info
        return info
    }

    private val seasonEpisodesCache = ConcurrentHashMap<String, List<TmdbEpisodeItem>>()

    suspend fun getSeasonEpisodes(tvId: Int, seasonNumber: Int): List<TmdbEpisodeItem> {
        val cacheKey = "${tvId}_season_$seasonNumber"
        seasonEpisodesCache[cacheKey]?.let { return it }
        val episodes = tmdbClient.fetchSeasonEpisodes(tvId, seasonNumber)
        if (episodes.isNotEmpty()) {
            seasonEpisodesCache[cacheKey] = episodes
        }
        return episodes
    }

    suspend fun getTrailerYoutubeKey(isSeries: Boolean, tmdbId: Int): String? =
        tmdbClient.fetchTrailerYoutubeKey(isSeries, tmdbId)

    suspend fun getItemById(isSeries: Boolean, tmdbId: Int): TmdbItem? =
        tmdbClient.fetchItemById(isSeries, tmdbId)

    fun clearCache() {
        feedCache.clear()
        scraperClient.clearCache()
        extendedInfoCache.clear()
        seasonEpisodesCache.clear()
        try {
            val prefs = YMediaApplication.instance.getSharedPreferences("tmdb_feed_cache", Context.MODE_PRIVATE)
            prefs.edit().clear().apply()
        } catch (_: Exception) {}
        try {
            DnsOverHttpsClient.client.cache?.evictAll()
        } catch (_: Exception) {}
    }
}
