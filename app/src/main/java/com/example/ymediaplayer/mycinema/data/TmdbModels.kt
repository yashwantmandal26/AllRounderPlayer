package com.example.ymediaplayer.mycinema.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

fun currentCinemaDateIso(): String = cinemaDateIso()

internal fun cinemaDateIso(dayOffset: Int = 0): String {
    val calendar = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, dayOffset) }
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.time)
}

private val isoDatePattern = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")

private fun cinemaUtcDateFormat() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
    isLenient = false
    timeZone = TimeZone.getTimeZone("UTC")
}

internal fun String?.validCinemaDate(): String? {
    if (this == null || !isoDatePattern.matches(this)) return null
    return takeIf { runCatching { cinemaUtcDateFormat().parse(it) }.isSuccess }
}

internal const val RECENT_RELEASE_LOOKBACK_DAYS = 29
internal const val RECENT_RELEASE_MIN_VOTES = 10
private const val RECENT_RELEASE_MIN_POPULARITY = 10.0

internal fun List<TmdbItem>.recentReleases(from: String, through: String): List<TmdbItem> =
    filter {
        (it.voteCount >= RECENT_RELEASE_MIN_VOTES || it.popularity >= RECENT_RELEASE_MIN_POPULARITY) &&
            !it.posterPath.isNullOrBlank() && it.posterPath != "null" &&
            it.premiereDate?.let { date -> date in from..through } == true
    }
        .distinctBy { it.isSeries to it.id }
        .sortedByDescending { it.premiereDate }

internal fun List<TmdbItem>.releasedTitles(through: String): List<TmdbItem> =
    filter { it.premiereDate?.let { date -> date <= through } == true }

internal fun List<TmdbItem>.upcomingReleases(today: String): List<TmdbItem> =
    filter { !it.isSeries && it.premiereDate?.let { date -> date > today } == true }
        .distinctBy { it.id }

@Serializable
data class TmdbSearchResponse(
    val page: Int = 1,
    val results: List<TmdbItem>,
    @SerialName("total_results") val totalResults: Int = 0,
    @SerialName("total_pages") val totalPages: Int = 0
)

internal enum class CinemaSort(val label: String) {
    POPULAR("Popular"), NEWEST("Newest"), RATING("Top Rated");

    fun apiOrder(series: Boolean): String = when (this) {
        POPULAR -> "popularity.desc"
        NEWEST -> if (series) "first_air_date.desc" else "primary_release_date.desc"
        RATING -> "vote_average.desc"
    }

    fun order(items: List<TmdbItem>): List<TmdbItem> = when (this) {
        POPULAR -> items.sortedByDescending { it.popularity }
        NEWEST -> items.sortedByDescending { it.premiereDate }
        RATING -> items.sortedByDescending { it.voteAverage }
    }
}

internal enum class CinemaMediaFilter(val label: String) {
    ALL("All types"), MOVIE("Movies"), TV("Series")
}

internal data class CinemaBrowse(
    val query: String = "",
    val genre: String? = null,
    val year: Int? = null,
    val sort: CinemaSort = CinemaSort.POPULAR,
    val media: CinemaMediaFilter = CinemaMediaFilter.ALL
)

internal data class CinemaPage(
    val items: List<TmdbItem>,
    val nextPages: Map<String, Int> = emptyMap()
)

internal enum class CinemaFeed(val cacheKey: String, val title: String) {
    RECENT("recent_premieres_curated", "RECENTLY RELEASED"),
    MOVIES("trending_movies", "TRENDING MOVIES"),
    INDIA("popular_indian_movies", "POPULAR INDIAN MOVIES"),
    SERIES("trending_series", "TOP WEB SERIES"),
    UPCOMING("upcoming_releases", "UPCOMING MOVIES")
}

val tmdbGenreMap: Map<Int, String> = mapOf(
    28 to "Action",
    12 to "Adventure",
    16 to "Animation",
    35 to "Comedy",
    80 to "Crime",
    99 to "Documentary",
    18 to "Drama",
    10751 to "Family",
    14 to "Fantasy",
    36 to "History",
    27 to "Horror",
    10402 to "Music",
    9648 to "Mystery",
    10749 to "Romance",
    878 to "Sci-Fi",
    10770 to "TV Movie",
    53 to "Thriller",
    10752 to "War",
    37 to "Western",
    10759 to "Action & Adventure",
    10762 to "Kids",
    10763 to "News",
    10764 to "Reality",
    10765 to "Sci-Fi & Fantasy",
    10766 to "Soap",
    10767 to "Talk",
    10768 to "War & Politics"
)

/**
 * Resolves a genre name/keyword string to (movieGenreId, tvGenreId).
 */
fun resolveTmdbGenreIds(genreName: String): Pair<Int?, Int?> {
    val clean = genreName.trim().lowercase()
    return when {
        clean.contains("action") -> Pair(28, 10759)
        clean.contains("adventure") -> Pair(12, 10759)
        clean.contains("animation") || clean.contains("anime") -> Pair(16, 16)
        clean.contains("comedy") -> Pair(35, 35)
        clean.contains("crime") -> Pair(80, 80)
        clean.contains("documentary") -> Pair(99, 99)
        clean.contains("drama") -> Pair(18, 18)
        clean.contains("family") -> Pair(10751, 10751)
        clean.contains("kids") -> Pair(null, 10762)
        clean.contains("fantasy") -> Pair(14, 10765)
        clean.contains("history") -> Pair(36, null)
        clean.contains("horror") -> Pair(27, null)
        clean.contains("music") -> Pair(10402, null)
        clean.contains("mystery") -> Pair(9648, 9648)
        clean.contains("romance") -> Pair(10749, null)
        clean.contains("sci-fi") || clean.contains("science") -> Pair(878, 10765)
        clean.contains("thrill") -> Pair(53, null)
        clean.contains("war") -> Pair(10752, 10768)
        clean.contains("western") -> Pair(37, 37)
        clean.contains("supernatural") -> Pair(14, 10765)
        clean.contains("shootout") -> Pair(28, 10759)
        clean.contains("police") -> Pair(80, 80)
        clean.contains("hunt") -> Pair(53, 9648)
        else -> {
            val match = tmdbGenreMap.entries.firstOrNull { it.value.equals(clean, ignoreCase = true) }
            if (match != null) Pair(match.key, match.key) else Pair(null, null)
        }
    }
}

@Serializable
data class TmdbItem(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    @SerialName("media_type") val mediaType: String? = "movie",
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val overview: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    val popularity: Double = 0.0,
    @SerialName("vote_count") val voteCount: Int = 0,
    val logoPath: String? = null,
    @SerialName("genre_ids") val genreIds: List<Int> = emptyList(),
    val selectedSeason: Int? = null,
    val selectedEpisode: Int? = null,
    @SerialName("original_title") val originalTitle: String? = null
) {
    val genreNames: List<String>
        get() = genreIds.mapNotNull { tmdbGenreMap[it] }

    val displayName: String
        get() = (title ?: name ?: "Untitled").trim()

    val baseDisplayName: String
        get() = displayName.replace(Regex("""\s+[Ss]\d{1,2}[Ee]\d{1,3}$"""), "").trim()

    val episodeCodeTag: String?
        get() = if (selectedSeason != null && selectedEpisode != null) {
            String.format(java.util.Locale.US, "S%02dE%02d", selectedSeason, selectedEpisode)
        } else null

    val displayNameWithEpisode: String
        get() {
            val tag = episodeCodeTag ?: return displayName
            return if (displayName.contains(tag, ignoreCase = true)) displayName else "$displayName $tag"
        }

    private val rawPremiereDate: String?
        get() = if (isSeries) firstAirDate else releaseDate

    val premiereDate: String?
        get() = rawPremiereDate.validCinemaDate()

    val displayYear: String
        get() = premiereDate?.take(4).orEmpty().ifEmpty {
            rawPremiereDate?.takeIf { it.length == 4 && it.all(Char::isDigit) }.orEmpty()
        }

    val isSeries: Boolean
        get() = mediaType?.lowercase() == "tv" || mediaType?.lowercase() == "series"

    val fullPosterUrl: String?
        get() = posterPath?.let { if (it.startsWith("http")) it else "https://image.tmdb.org/t/p/w780$it" }

    val fullBackdropUrl: String?
        get() = backdropPath?.let { if (it.startsWith("http")) it else "https://image.tmdb.org/t/p/w1280$it" }

    val fullLogoUrl: String?
        get() = logoPath?.let { if (it.startsWith("http")) it else "https://image.tmdb.org/t/p/w500$it" }

    val ratingFormatted: String
        get() = if (voteAverage > 0) String.format(java.util.Locale.US, "%.1f", voteAverage) else "—"

    val isUnreleased: Boolean
        get() = premiereDate?.let { it > currentCinemaDateIso() } == true

    val daysUntilRelease: Int?
        get() {
            val release = premiereDate ?: return null
            val today = currentCinemaDateIso()
            if (release < today) return null
            val format = cinemaUtcDateFormat()
            val releaseTime = format.parse(release)?.time ?: return null
            val todayTime = format.parse(today)?.time ?: return null
            return ((releaseTime - todayTime) / (24 * 60 * 60 * 1000L)).toInt()
        }

    val countdownLabel: String
        get() {
            val days = daysUntilRelease ?: return formattedReleaseDate
            return when {
                days == 0 -> "Releasing Today!"
                days == 1 -> "Releasing Tomorrow!"
                days < 7 -> "Releasing in $days days"
                days < 30 -> "In ${days / 7} weeks"
                days < 60 -> "In 1 month"
                else -> "In ${days / 30} months"
            }
        }

    val formattedReleaseDate: String
        get() {
            val date = premiereDate ?: return ""
            val parsed = cinemaUtcDateFormat().parse(date) ?: return ""
            return SimpleDateFormat("d MMM yyyy", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(parsed)
        }
}

@Serializable
data class CinemaWatchHistoryItem(
    val id: Int,
    val title: String,
    val posterUrl: String? = null,
    val isSeries: Boolean = false,
    val year: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val progressMs: Long = 0L,
    val durationMs: Long = 0L
) {
    val progressPercent: Int
        get() = if (durationMs > 0L) ((progressMs * 100) / durationMs).toInt().coerceIn(0, 100) else 0

    val timeAgoFormatted: String
        get() {
            val diffSec = (System.currentTimeMillis() - timestamp) / 1000
            return when {
                diffSec < 60 -> "Just now"
                diffSec < 3600 -> "${diffSec / 60}m ago"
                diffSec < 86400 -> "${diffSec / 3600}h ago"
                diffSec < 604800 -> "${diffSec / 86400}d ago"
                else -> "${diffSec / 604800}w ago"
            }
        }

    fun toTmdbItem(): TmdbItem {
        return TmdbItem(
            id = id,
            title = if (!isSeries) title else null,
            name = if (isSeries) title else null,
            mediaType = if (isSeries) "tv" else "movie",
            posterPath = posterUrl,
            backdropPath = null,
            overview = "",
            releaseDate = if (!isSeries) year else null,
            firstAirDate = if (isSeries) year else null,
            voteAverage = 0.0
        )
    }
}

@Serializable
data class TmdbExternalIds(
    val id: Int = 0,
    @SerialName("imdb_id") val imdbId: String? = null
)

@Serializable
data class TmdbVideosResponse(
    val id: Int = 0,
    val results: List<TmdbVideoItem> = emptyList()
)

@Serializable
data class TmdbVideoItem(
    val key: String = "",
    val site: String = "",
    val type: String = "",
    val name: String = "",
    val official: Boolean = false
)

enum class CinemaWatchAccess(val apiKey: String, val label: String) {
    SUBSCRIPTION("flatrate", "Subscription"),
    FREE("free", "Free"),
    ADS("ads", "Free with ads"),
    RENT("rent", "Rent"),
    BUY("buy", "Buy")
}

@Serializable
data class TmdbWatchProviderItem(
    @SerialName("provider_id") val providerId: Int = 0,
    @SerialName("provider_name") val providerName: String = "",
    @SerialName("logo_path") val logoPath: String? = null,
    val access: CinemaWatchAccess = CinemaWatchAccess.SUBSCRIPTION
) {
    val fullLogoUrl: String?
        get() = logoPath?.let { "https://image.tmdb.org/t/p/w185$it" }
}

@Serializable
data class TmdbCastMember(
    val id: Int = 0,
    val name: String = "",
    val character: String = "",
    @SerialName("profile_path") val profilePath: String? = null
) {
    val fullProfileUrl: String?
        get() = profilePath?.let { "https://image.tmdb.org/t/p/w185$it" }
}

@Serializable
data class TmdbMediaImage(
    val filePath: String = "",
    val isBackdrop: Boolean = false
) {
    val fullImageUrl: String
        get() = if (isBackdrop) "https://image.tmdb.org/t/p/w780$filePath" else "https://image.tmdb.org/t/p/w500$filePath"
}

@Serializable
data class TmdbSeasonInfo(
    val seasonNumber: Int,
    val name: String,
    val episodeCount: Int = 0,
    val posterPath: String? = null,
    val overview: String? = null
)

@Serializable
data class TmdbEpisodeItem(
    val seasonNumber: Int,
    val episodeNumber: Int,
    val name: String,
    val overview: String? = null,
    val airDate: String? = null,
    val stillPath: String? = null,
    val voteAverage: Double = 0.0
) {
    val released: Boolean
        get() = airDate.validCinemaDate()?.let { it <= currentCinemaDateIso() } == true

    val episodeCode: String
        get() = String.format(java.util.Locale.US, "S%02d E%02d", seasonNumber, episodeNumber)

    val fullStillUrl: String?
        get() = stillPath?.let { if (it.startsWith("http")) it else "https://image.tmdb.org/t/p/w780$it" }
}

@Serializable
data class CinemaExtendedInfo(
    val budget: Long = 0L,
    val revenue: Long = 0L,
    val status: String? = null,
    val collectionName: String? = null,
    val collectionId: Int? = null,
    val previousParts: List<TmdbItem> = emptyList(),
    val topCast: List<TmdbCastMember> = emptyList(),
    val galleryImages: List<TmdbMediaImage> = emptyList(),
    val watchProviders: List<TmdbWatchProviderItem> = emptyList(),
    val releaseDate: String? = null,
    val tmdbWatchLink: String? = null,
    val seasons: List<TmdbSeasonInfo> = emptyList(),
    val logoPath: String? = null,
    val genres: List<String> = emptyList(),
    val runtimeMinutes: Int = 0,
    val imdbRating: String? = null
) {
    val formattedRuntime: String
        get() {
            if (runtimeMinutes <= 0) return ""
            val h = runtimeMinutes / 60
            val m = runtimeMinutes % 60
            return if (h > 0 && m > 0) "${h}H ${m}M" else if (h > 0) "${h}H" else "${m}M"
        }

    val budgetFormatted: String
        get() = formatCurrencyWithInr(budget)

    val revenueFormatted: String
        get() = if (revenue > 0) formatCurrencyWithInr(revenue) else "Pending / Undisclosed"

    val boxOfficeVerdict: BoxOfficeVerdict?
        get() {
            if (budget <= 0L || revenue <= 0L) return null
            val ratio = revenue.toDouble() / budget.toDouble()
            return when {
                ratio >= 3.0 -> BoxOfficeVerdict.ALL_TIME_BLOCKBUSTER
                ratio >= 2.2 -> BoxOfficeVerdict.SUPERHIT
                ratio >= 1.5 -> BoxOfficeVerdict.HIT
                ratio >= 1.0 -> BoxOfficeVerdict.AVERAGE
                else -> BoxOfficeVerdict.UNDERPERFORMED
            }
        }
}

enum class BoxOfficeVerdict(val label: String, val colorHex: Long) {
    ALL_TIME_BLOCKBUSTER("🔥 ALL-TIME BLOCKBUSTER", 0xFF00E676),
    SUPERHIT("🌟 SUPERHIT", 0xFF00E5FF),
    HIT("📈 HIT / PROFITABLE", 0xFF26A69A),
    AVERAGE("⚖️ AVERAGE / RECOVERED", 0xFFFFB300),
    UNDERPERFORMED("📉 UNDERPERFORMED", 0xFFFF5252)
}

fun formatCurrencyWithInr(amountUsd: Long): String {
    if (amountUsd <= 0L) return "Not Disclosed"
    val usdStr = when {
        amountUsd >= 1_000_000_000 -> String.format(java.util.Locale.US, "$%.2fB", amountUsd / 1_000_000_000.0)
        amountUsd >= 1_000_000 -> String.format(java.util.Locale.US, "$%.1fM", amountUsd / 1_000_000.0)
        amountUsd >= 1_000 -> String.format(java.util.Locale.US, "$%,d", amountUsd)
        else -> "$$amountUsd"
    }
    // Approx INR calculation: 1 USD ≈ 84 INR. 1 Crore = 10,000,000 INR
    val inrCrores = (amountUsd * 84.0) / 10_000_000.0
    val inrStr = when {
        inrCrores >= 1.0 -> String.format(java.util.Locale.US, " (~₹%.0f Cr)", inrCrores)
        else -> ""
    }
    return "$usdStr$inrStr"
}
