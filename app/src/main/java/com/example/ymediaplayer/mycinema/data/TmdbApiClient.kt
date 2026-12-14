package com.example.ymediaplayer.mycinema.data

import com.example.ymediaplayer.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder

class TmdbApiClient(
    private val apiKey: String = BuildConfig.TMDB_API_KEY,
    private val httpClient: OkHttpClient = DnsOverHttpsClient.client
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val imdbIdCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    private suspend fun fetchTitlePage(path: String, query: String, mediaType: String? = null): TmdbSearchResponse =
        withContext(Dispatchers.IO) {
            check(apiKey.isNotBlank()) { "TMDB is not configured" }
            val url = "https://api.themoviedb.org/3/$path?api_key=$apiKey&$query"
            httpClient.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) throw IOException("TMDB request failed (HTTP ${response.code})")
                val page = json.decodeFromString<TmdbSearchResponse>(response.body.string())
                page.copy(results = page.results.mapNotNull { item ->
                    when {
                        item.id <= 0 -> null
                        mediaType != null -> item.copy(mediaType = mediaType)
                        item.mediaType == "movie" || item.mediaType == "tv" -> item
                        else -> null
                    }
                }.distinctBy { it.isSeries to it.id })
            }
        }

    private suspend fun fetchTitles(path: String, query: String, mediaType: String? = null): List<TmdbItem> =
        fetchTitlePage(path, query, mediaType).results

    suspend fun searchMulti(query: String): List<TmdbItem> {
        if (query.isBlank()) return emptyList()
        return try {
            browse(CinemaBrowse(query = query.trim())).items
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal suspend fun browse(request: CinemaBrowse, nextPages: Map<String, Int>? = null): CinemaPage =
        coroutineScope {
            val (movieGenre, tvGenre) = request.genre?.let(::resolveTmdbGenreIds) ?: (null to null)
            val searching = request.query.isNotBlank()
            val startingPages = when {
                searching && request.year == null -> mapOf("multi" to 1)
                else -> buildMap {
                    if (request.media != CinemaMediaFilter.TV && (searching || movieGenre != null)) put("movie", 1)
                    if (request.media != CinemaMediaFilter.MOVIE && (searching || tvGenre != null)) put("tv", 1)
                }
            }
            val today = currentCinemaDateIso()
            val pages = (nextPages ?: startingPages).map { (type, page) ->
                async {
                    val series = type == "tv"
                    val yearKey = if (series) "first_air_date_year" else "primary_release_year"
                    val yearArg = request.year?.let { "&$yearKey=$it" }.orEmpty()
                    val args = if (searching) {
                        "query=${URLEncoder.encode(request.query, "UTF-8")}$yearArg"
                    } else {
                        val upperDateKey = if (series) "first_air_date.lte" else "primary_release_date.lte"
                        val genre = if (series) tvGenre else movieGenre
                        "with_genres=$genre&$upperDateKey=$today&sort_by=${request.sort.apiOrder(series)}&vote_count.gte=10$yearArg"
                    }
                    val path = if (searching) "search/$type" else "discover/$type"
                    val response = fetchTitlePage(path, "$args&include_adult=false&page=$page", type.takeUnless { it == "multi" })
                    val items = response.results.filter { item ->
                        (request.year == null || item.displayYear == request.year.toString()) &&
                            (searching || (item.premiereDate?.let { it <= today } == true &&
                                (if (series) tvGenre else movieGenre) in item.genreIds))
                    }
                    val next = if (page < response.totalPages.coerceAtMost(500)) page + 1 else null
                    Triple(type, items, next)
                }
            }.map { it.await() }
            CinemaPage(
                items = pages.flatMap { it.second },
                nextPages = pages.mapNotNull { (type, _, page) -> page?.let { type to it } }.toMap()
            )
        }

    suspend fun fetchTrending(isSeries: Boolean = false): List<TmdbItem> {
        val type = if (isSeries) "tv" else "movie"
        return fetchTitles("trending/$type/week", "language=en-US", type)
    }

    suspend fun fetchPopularIndianMovies(): List<TmdbItem> = fetchTitles(
        "discover/movie",
        "with_origin_country=IN&primary_release_date.lte=${currentCinemaDateIso()}" +
            "&sort_by=popularity.desc&vote_count.gte=10&include_adult=false",
        "movie"
    )

    suspend fun fetchRecentlyReleased(from: String, through: String): List<TmdbItem> = coroutineScope {
        val common = "sort_by=popularity.desc&include_adult=false"
        val voteFilter = "vote_count.gte=$RECENT_RELEASE_MIN_VOTES"
        val movieQuery = "primary_release_date.gte=$from&primary_release_date.lte=$through&with_runtime.gte=60&$common"
        val movies = async { fetchTitles("discover/movie", "$movieQuery&$voteFilter", "movie") }
        val indianMovies = async {
            try {
                fetchTitles("discover/movie", "$movieQuery&with_origin_country=IN", "movie")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The extra regional selection must not block the primary recent feed.
                emptyList()
            }
        }
        val series = async {
            fetchTitles(
                "discover/tv",
                "first_air_date.gte=$from&first_air_date.lte=$through&include_null_first_air_dates=false&$common&$voteFilter",
                "tv"
            )
        }
        fun featured(items: List<TmdbItem>, limit: Int): List<TmdbItem> =
            items.recentReleases(from, through).sortedByDescending { it.popularity }.take(limit)

        (featured(movies.await(), 10) + featured(indianMovies.await(), 5) + featured(series.await(), 6))
            .recentReleases(from, through)
    }

    suspend fun fetchUpcomingMovies(): List<TmdbItem> {
        val tomorrow = cinemaDateIso(1)
        return fetchTitles(
            "discover/movie",
            "primary_release_date.gte=$tomorrow&sort_by=popularity.desc&include_adult=false",
            "movie"
        )
    }

    suspend fun fetchCinemaExtendedInfo(
        isSeries: Boolean,
        id: Int
    ): CinemaExtendedInfo = withContext(Dispatchers.IO) {
        if (id <= 0 || apiKey.isBlank()) return@withContext CinemaExtendedInfo()
        try {
            val endpoint = if (isSeries) "tv" else "movie"
            val url = "https://api.themoviedb.org/3/$endpoint/$id?api_key=$apiKey&append_to_response=watch/providers,credits,images,external_ids"
            val request = Request.Builder().url(url).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext CinemaExtendedInfo()
                val body = response.body?.string() ?: return@withContext CinemaExtendedInfo()
                val root = org.json.JSONObject(body)

                val budget = root.optLong("budget", 0L)
                val revenue = root.optLong("revenue", 0L)
                val status = root.optString("status").takeIf { it.isNotBlank() }

                // Parse Genres
                val parsedGenres = mutableListOf<String>()
                val genresArr = root.optJSONArray("genres")
                if (genresArr != null) {
                    for (i in 0 until genresArr.length()) {
                        val g = genresArr.optJSONObject(i) ?: continue
                        val gName = g.optString("name")
                        if (gName.isNotBlank()) {
                            parsedGenres.add(gName)
                        }
                    }
                }

                // Parse Runtime (minutes)
                var runtimeMinutes = root.optInt("runtime", 0)
                if (runtimeMinutes <= 0 && isSeries) {
                    val epRunTimeArr = root.optJSONArray("episode_run_time")
                    if (epRunTimeArr != null && epRunTimeArr.length() > 0) {
                        runtimeMinutes = epRunTimeArr.optInt(0, 0)
                    }
                }

                // Parse IMDb ID and fetch Cinemeta IMDb Rating
                val externalIds = root.optJSONObject("external_ids")
                var imdbId = externalIds?.optString("imdb_id")?.trim() ?: ""
                if (imdbId.isBlank()) {
                    imdbId = root.optString("imdb_id").trim()
                }
                if (imdbId.startsWith("tt", ignoreCase = true)) {
                    imdbIdCache["${if (isSeries) "tv" else "movie"}_$id"] = imdbId
                }
                val imdbRating = if (imdbId.startsWith("tt", ignoreCase = true)) {
                    fetchCinemetaImdbRating(isSeries, imdbId)
                } else null

                val indiaProviders = root.optJSONObject("watch/providers")
                    ?.optJSONObject("results")?.optJSONObject("IN")
                val tmdbWatchLink = indiaProviders?.optString("link")?.takeIf { it.isNotBlank() }
                val providersList = buildList {
                    for (access in CinemaWatchAccess.entries) {
                        val providers = indiaProviders?.optJSONArray(access.apiKey) ?: continue
                        for (i in 0 until providers.length()) {
                            val provider = providers.optJSONObject(i) ?: continue
                            val providerId = provider.optInt("provider_id")
                            val name = provider.optString("provider_name")
                            if (providerId <= 0 || name.isBlank() || name == "null") continue
                            add(TmdbWatchProviderItem(
                                providerId = providerId,
                                providerName = name,
                                access = access,
                                logoPath = provider.optString("logo_path").takeIf { it.isNotBlank() && it != "null" }
                            ))
                        }
                    }
                }.distinctBy { it.access to it.providerId }

                // Parse Top Cast
                val topCast = mutableListOf<TmdbCastMember>()
                val creditsObj = root.optJSONObject("credits") ?: root.optJSONObject("aggregate_credits")
                val castArr = creditsObj?.optJSONArray("cast")
                if (castArr != null) {
                    val limit = minOf(16, castArr.length())
                    for (i in 0 until limit) {
                        val cObj = castArr.optJSONObject(i) ?: continue
                        val name = cObj.optString("name").ifBlank { cObj.optString("original_name") }
                        if (name.isBlank()) continue
                        val character = cObj.optString("character").ifBlank {
                            cObj.optJSONArray("roles")?.optJSONObject(0)?.optString("character") ?: ""
                        }
                        val profilePath = cObj.optString("profile_path").takeIf { it.isNotBlank() }
                        topCast.add(
                            TmdbCastMember(
                                id = cObj.optInt("id"),
                                name = name,
                                character = character,
                                profilePath = profilePath
                            )
                        )
                    }
                }

                // Parse Gallery Photos & Posters
                val galleryImages = mutableListOf<TmdbMediaImage>()
                val imagesObj = root.optJSONObject("images")
                val backdrops = imagesObj?.optJSONArray("backdrops")
                val posters = imagesObj?.optJSONArray("posters")

                if (backdrops != null) {
                    val bLimit = minOf(12, backdrops.length())
                    for (i in 0 until bLimit) {
                        val b = backdrops.optJSONObject(i) ?: continue
                        val path = b.optString("file_path")
                        if (path.isNotBlank()) {
                            galleryImages.add(TmdbMediaImage(filePath = path, isBackdrop = true))
                        }
                    }
                }

                if (posters != null) {
                    val pLimit = minOf(12, posters.length())
                    for (i in 0 until pLimit) {
                        val p = posters.optJSONObject(i) ?: continue
                        val path = p.optString("file_path")
                        if (path.isNotBlank()) {
                            galleryImages.add(TmdbMediaImage(filePath = path, isBackdrop = false))
                        }
                    }
                }

                // Parse Title Logo
                var titleLogoPath: String? = null
                val logos = imagesObj?.optJSONArray("logos")
                if (logos != null && logos.length() > 0) {
                    var bestLogo: String? = null
                    for (i in 0 until logos.length()) {
                        val lObj = logos.optJSONObject(i) ?: continue
                        val lang = lObj.optString("iso_639_1")
                        val path = lObj.optString("file_path")
                        if (path.isNotBlank()) {
                            if (lang.equals("en", ignoreCase = true) || bestLogo == null) {
                                bestLogo = path
                                if (lang.equals("en", ignoreCase = true)) break
                            }
                        }
                    }
                    titleLogoPath = bestLogo
                }

                // Parse Seasons (for TV Series)
                val seasonsList = mutableListOf<TmdbSeasonInfo>()
                val seasonsArr = root.optJSONArray("seasons")
                if (seasonsArr != null) {
                    for (i in 0 until seasonsArr.length()) {
                        val sObj = seasonsArr.optJSONObject(i) ?: continue
                        val sNum = sObj.optInt("season_number")
                        val sName = sObj.optString("name").ifBlank { "Season $sNum" }
                        val epCount = sObj.optInt("episode_count", 0)
                        val poster = sObj.optString("poster_path").takeIf { it.isNotBlank() }
                        val overview = sObj.optString("overview").takeIf { it.isNotBlank() }
                        seasonsList.add(
                            TmdbSeasonInfo(
                                seasonNumber = sNum,
                                name = sName,
                                episodeCount = epCount,
                                posterPath = poster,
                                overview = overview
                            )
                        )
                    }
                }

                // Parse Collection / Prequels & Sequels
                var collectionName: String? = null
                var collectionId: Int? = null
                val previousParts = mutableListOf<TmdbItem>()

                val collObj = root.optJSONObject("belongs_to_collection")
                if (collObj != null) {
                    collectionId = collObj.optInt("id")
                    collectionName = collObj.optString("name")
                    if (collectionId > 0) {
                        try {
                            val collUrl = "https://api.themoviedb.org/3/collection/$collectionId?api_key=$apiKey"
                            val collReq = Request.Builder().url(collUrl).build()
                            httpClient.newCall(collReq).execute().use { collResp ->
                                if (collResp.isSuccessful) {
                                    val collBody = collResp.body?.string()
                                    if (!collBody.isNullOrBlank()) {
                                        val collJson = org.json.JSONObject(collBody)
                                        val partsArr = collJson.optJSONArray("parts")
                                        if (partsArr != null) {
                                            for (j in 0 until partsArr.length()) {
                                                val part = partsArr.optJSONObject(j) ?: continue
                                                val partId = part.optInt("id")
                                                if (partId == id) continue // Skip the current movie itself
                                                val partDate = part.optString("release_date")
                                                previousParts.add(
                                                    TmdbItem(
                                                        id = partId,
                                                        title = part.optString("title"),
                                                        mediaType = "movie",
                                                        posterPath = part.optString("poster_path").takeIf { it.isNotBlank() },
                                                        backdropPath = part.optString("backdrop_path").takeIf { it.isNotBlank() },
                                                        overview = part.optString("overview"),
                                                        releaseDate = partDate,
                                                        voteAverage = part.optDouble("vote_average", 0.0)
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            android.util.Log.w("TmdbApiClient", "Error fetching collection: ${e.message}")
                        }
                    }
                }

                // Sort chronological by release date
                previousParts.sortBy { it.releaseDate ?: "" }

                CinemaExtendedInfo(
                    budget = budget,
                    revenue = revenue,
                    status = status,
                    collectionName = collectionName,
                    collectionId = collectionId,
                    previousParts = previousParts,
                    topCast = topCast,
                    galleryImages = galleryImages,
                    watchProviders = providersList,
                    releaseDate = root.optString(if (isSeries) "first_air_date" else "release_date").validCinemaDate(),
                    tmdbWatchLink = tmdbWatchLink,
                    seasons = seasonsList,
                    logoPath = titleLogoPath,
                    genres = parsedGenres,
                    runtimeMinutes = runtimeMinutes,
                    imdbRating = imdbRating
                )
            }
        } catch (e: Exception) {
            android.util.Log.e("TmdbApiClient", "Error fetching extended info: ${e.message}")
            CinemaExtendedInfo()
        }
    }

    suspend fun fetchSeasonEpisodes(tvId: Int, seasonNumber: Int): List<TmdbEpisodeItem> = withContext(Dispatchers.IO) {
        check(tvId > 0 && apiKey.isNotBlank())
        val url = "https://api.themoviedb.org/3/tv/$tvId/season/$seasonNumber?api_key=$apiKey"
        val request = Request.Builder().url(url).build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("TMDB request failed (HTTP ${response.code})")
            val body = response.body.string()
            val root = org.json.JSONObject(body)
            val episodesArr = root.optJSONArray("episodes") ?: return@withContext emptyList()
            val list = mutableListOf<TmdbEpisodeItem>()
            for (i in 0 until episodesArr.length()) {
                val epObj = episodesArr.optJSONObject(i) ?: continue
                val epNum = epObj.optInt("episode_number")
                val name = epObj.optString("name").ifBlank { "Episode $epNum" }
                val overview = epObj.optString("overview").takeIf { it.isNotBlank() }
                val airDate = epObj.optString("air_date").validCinemaDate()
                val stillPath = epObj.optString("still_path").takeIf { it.isNotBlank() }
                val voteAvg = epObj.optDouble("vote_average", 0.0)
                list.add(
                    TmdbEpisodeItem(
                        seasonNumber = seasonNumber,
                        episodeNumber = epNum,
                        name = name,
                        overview = overview,
                        airDate = airDate,
                        stillPath = stillPath,
                        voteAverage = voteAvg
                    )
                )
            }
            list
        }
    }

    suspend fun getImdbIdForTmdb(isSeries: Boolean, tmdbId: Int): String = withContext(Dispatchers.IO) {
        if (tmdbId <= 0 || apiKey.isBlank()) return@withContext ""
        val cacheKey = "${if (isSeries) "tv" else "movie"}_$tmdbId"
        imdbIdCache[cacheKey]?.let { return@withContext it }

        try {
            val endpoint = if (isSeries) "tv" else "movie"
            val url = "https://api.themoviedb.org/3/$endpoint/$tmdbId/external_ids?api_key=$apiKey"
            val request = Request.Builder().url(url).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext ""
                val body = response.body?.string() ?: return@withContext ""
                val parsed = json.decodeFromString<TmdbExternalIds>(body)
                val imdbId = parsed.imdbId?.trim() ?: ""
                if (imdbId.startsWith("tt", ignoreCase = true)) {
                    imdbIdCache[cacheKey] = imdbId
                    return@withContext imdbId
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("TmdbApiClient", "Error getting IMDB id: ${e.message}")
        }
        ""
    }

    private val cinemetaRatingCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    suspend fun fetchCinemetaImdbRating(isSeries: Boolean, imdbId: String): String? = withContext(Dispatchers.IO) {
        if (imdbId.isBlank() || !imdbId.startsWith("tt", ignoreCase = true)) return@withContext null
        cinemetaRatingCache[imdbId]?.let { return@withContext it }
        try {
            val type = if (isSeries) "series" else "movie"
            val url = "https://v3-cinemeta.strem.io/meta/$type/$imdbId.json"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string() ?: return@withContext null
                val root = org.json.JSONObject(body)
                val meta = root.optJSONObject("meta") ?: return@withContext null
                val ratingStr = meta.optString("imdbRating").takeIf { it.isNotBlank() && it != "null" && it != "0" }
                if (ratingStr != null) {
                    cinemetaRatingCache[imdbId] = ratingStr
                    return@withContext ratingStr
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("TmdbApiClient", "Error fetching Cinemeta rating for $imdbId: ${e.message}")
        }
        null
    }

    suspend fun fetchTrailerYoutubeKey(isSeries: Boolean, tmdbId: Int): String? = withContext(Dispatchers.IO) {
        if (tmdbId <= 0 || apiKey.isBlank()) return@withContext null
        try {
            val endpoint = if (isSeries) "tv" else "movie"
            val url = "https://api.themoviedb.org/3/$endpoint/$tmdbId/videos?api_key=$apiKey"
            val request = Request.Builder().url(url).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string() ?: return@withContext null
                val parsed = json.decodeFromString<TmdbVideosResponse>(body)
                val trailer = parsed.results
                    .filter {
                        it.site.equals("YouTube", ignoreCase = true) && it.key.isNotBlank() &&
                            (it.type.equals("Trailer", ignoreCase = true) || it.type.equals("Teaser", ignoreCase = true))
                    }
                    .maxByOrNull { item ->
                        var score = 0
                        if (item.official) score += 20
                        if (item.type.equals("Trailer", ignoreCase = true)) score += 10
                        if (item.name.contains("Official Trailer", ignoreCase = true)) score += 15
                        else if (item.name.contains("Trailer", ignoreCase = true)) score += 5
                        else if (item.type.equals("Teaser", ignoreCase = true)) score += 2
                        score
                    }
                trailer?.key
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchItemById(isSeries: Boolean, tmdbId: Int): TmdbItem? = withContext(Dispatchers.IO) {
        if (tmdbId <= 0 || apiKey.isBlank()) return@withContext null
        try {
            val endpoint = if (isSeries) "tv" else "movie"
            val url = "https://api.themoviedb.org/3/$endpoint/$tmdbId?api_key=$apiKey"
            val request = Request.Builder().url(url).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string() ?: return@withContext null
                val item = json.decodeFromString<TmdbItem>(body)
                item.copy(mediaType = if (isSeries) "tv" else "movie")
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchTitleLogo(type: String, tmdbId: Int): String? = withContext(Dispatchers.IO) {
        if (tmdbId <= 0 || apiKey.isBlank()) return@withContext null
        try {
            val endpoint = if (type.lowercase() == "tv" || type.lowercase() == "series") "tv" else "movie"
            val url = "https://api.themoviedb.org/3/$endpoint/$tmdbId/images?api_key=$apiKey"
            val request = Request.Builder().url(url).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string() ?: return@withContext null
                val root = org.json.JSONObject(body)
                val logos = root.optJSONArray("logos") ?: return@withContext null
                var bestLogo: String? = null
                for (i in 0 until logos.length()) {
                    val lObj = logos.optJSONObject(i) ?: continue
                    val lang = lObj.optString("iso_639_1")
                    val path = lObj.optString("file_path")
                    if (path.isNotBlank()) {
                        if (lang.equals("en", ignoreCase = true) || bestLogo == null) {
                            bestLogo = path
                            if (lang.equals("en", ignoreCase = true)) break
                        }
                    }
                }
                bestLogo
            }
        } catch (_: Exception) {
            null
        }
    }
}
