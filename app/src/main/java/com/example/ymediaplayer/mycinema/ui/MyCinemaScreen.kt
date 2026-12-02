package com.example.ymediaplayer.mycinema.ui

import android.content.Intent
import android.widget.Toast
import com.example.ymediaplayer.MainActivity
import com.example.ymediaplayer.ui.AppToast
import com.example.ymediaplayer.ui.holdActionHint
import com.example.ymediaplayer.ui.rememberAdaptiveLayout
import kotlinx.coroutines.CancellationException
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import com.example.ymediaplayer.ui.RecentSearchHistoryRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import com.example.ymediaplayer.ui.HapticType
import com.example.ymediaplayer.ui.performHaptic
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.ui.platform.LocalContext
import com.example.ymediaplayer.data.AppPreferences
import com.example.ymediaplayer.mycinema.data.MyCinemaRepository
import com.example.ymediaplayer.mycinema.data.TmdbItem
import com.example.ymediaplayer.mycinema.data.TorrentSource
import com.example.ymediaplayer.mycinema.data.currentCinemaDateIso
import com.example.ymediaplayer.theme.LocalAppColors
import com.example.ymediaplayer.ui.LocalObservedRefreshRate
import com.example.ymediaplayer.ui.homeSearchSurface
import com.example.ymediaplayer.ui.bounceClick
import com.example.ymediaplayer.ui.buildVideoThumbnailRequest
import com.example.ymediaplayer.ui.smoothFrameRate
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class OfflineCinemaMovie(
    val file: java.io.File,
    val title: String,
    val sizeFormatted: String,
    val durationFormatted: String,
    val durationMs: Long = 0L,
    val posterUrl: String? = null
)

private val MOVIE_PREFIX_REGEX = Regex("(?i)^(www\\.[a-zA-Z0-9.-]+\\s*[-_]?\\s*|\\[[^\\]]+\\]\\s*)")
private val MOVIE_BRACKET_REGEX = Regex("(?i)\\[[^\\]]+\\]")
private val MOVIE_SEASON_REGEX = Regex("(?i)\\b(s\\d{1,2}[._\\s-]*e\\d{1,3}|s\\d{1,2}|season[._\\s-]*\\d{1,2}|\\d{1,2}x\\d{1,3})\\b.*")
private val MOVIE_TAG_REGEX = Regex("(?i)\\b(1080p|720p|4k|2160p|480p|bluray|blu-ray|web-?dl|webrip|hdr|hdr10|hevc|x264|x265|h264|h265|aac|ddp|ac3|dts|yify|yts|proper|repack|dvdrip|brrip|bdrip|remux|hindi|tamil|telugu|dual\\s*audio)\\b.*")
private val MOVIE_YEAR_REGEX = Regex("\\b(19\\d\\d|20\\d\\d)\\b.*")

internal fun cleanMovieFileName(rawName: String): String {
    var name = rawName
    // Strip site/release group prefixes like "www.1TamilMV.solar - ", "[YTS.MX] ", etc.
    name = name.replace(MOVIE_PREFIX_REGEX, "")
    name = name.replace(MOVIE_BRACKET_REGEX, "")
    name = name.replace(".", " ").replace("_", " ").replace("-", " ")
    // Strip season/episode tags, codec, resolution, and trailing quality tags
    name = name.replace(MOVIE_SEASON_REGEX, "")
    name = name.replace(MOVIE_TAG_REGEX, "")
    name = name.replace(MOVIE_YEAR_REGEX, "")
    return name.trim()
}

@Composable
fun MyCinemaScreen(
    repository: MyCinemaRepository = remember { MyCinemaRepository() },
    refreshTrigger: Int = 0,
    onDetailStateChanged: (Boolean) -> Unit = {},
    onPlayOfflineMovie: (OfflineCinemaMovie, List<OfflineCinemaMovie>) -> Unit = { _, _ -> },
    onStreamSource: (TmdbItem, TorrentSource, String?) -> Unit,
    onDownloadSource: (TmdbItem, TorrentSource) -> Unit,
    libraryOpenType: String? = null,
    onCloseLibrary: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val view = LocalView.current
    val adaptive = rememberAdaptiveLayout()
    val appPreferences = remember { AppPreferences(context) }

    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    // Card width dynamically calculated so ~2.4 cards fit horizontally cleanly across screen sizes.
    val movieCardWidth = remember(screenWidth, adaptive.widthClass) {
        adaptive.carouselCardWidth(
            narrow = ((screenWidth - 28.dp - 20.dp) / 2.35f).coerceIn(112.dp, 136.dp),
            standard = ((screenWidth - 32.dp - 24.dp) / 2.45f).coerceIn(124.dp, 152.dp),
            tablet = 172.dp
        )
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var isCinemaSearchFocused by remember { mutableStateOf(false) }
    var cinemaRecentSearches by remember { mutableStateOf(appPreferences.getCinemaRecentSearches()) }
    var searchResults by remember { mutableStateOf<List<TmdbItem>>(emptyList()) }

    var offlineMovies by remember { mutableStateOf<List<OfflineCinemaMovie>>(emptyList()) }
    val cinemaDownloadsMap by com.example.ymediaplayer.mycinema.service.TorrentEngine.downloads.collectAsState()

    var recentlyReleased by remember { mutableStateOf(repository.getMemoryCachedRecentlyReleased()) }
    var trendingMovies by remember { mutableStateOf(repository.getMemoryCachedTrendingMovies()) }
    var trendingSeries by remember { mutableStateOf(repository.getMemoryCachedTrendingSeries()) }
    var trendingIndia by remember { mutableStateOf(repository.getMemoryCachedTrendingIndia()) }

    var upcomingFilter by remember { mutableStateOf("ALL") } // "ALL", "THEATRICAL", "OTT"
    var upcomingMovies by remember { mutableStateOf<List<TmdbItem>>(emptyList()) }
    var isLoadingUpcoming by remember { mutableStateOf(false) }

    var selectedGenreFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var genreSortFilter by rememberSaveable { mutableStateOf("POPULAR") } // "POPULAR", "NEWEST", "RATING"
    var genreTypeFilter by rememberSaveable { mutableStateOf("ALL") } // "ALL", "MOVIE", "TV"
    var genreRecommendations by remember { mutableStateOf<List<TmdbItem>>(emptyList()) }
    var isLoadingGenreRecommendations by remember { mutableStateOf(false) }

    LaunchedEffect(selectedGenreFilter) {
        val g = selectedGenreFilter
        genreSortFilter = "POPULAR"
        genreTypeFilter = "ALL"
        if (g.isNullOrBlank()) {
            genreRecommendations = emptyList()
            isLoadingGenreRecommendations = false
        } else {
            isLoadingGenreRecommendations = true
            try {
                genreRecommendations = repository.getMediaByGenre(g)
            } finally {
                isLoadingGenreRecommendations = false
            }
        }
    }

    var isLoadingFeed by remember { mutableStateOf(recentlyReleased.isEmpty() && trendingMovies.isEmpty()) }
    var currentDateKey by remember { mutableStateOf(currentCinemaDateIso()) }
    var lastFeedDateKey by remember { mutableStateOf(currentDateKey) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            val latestDate = currentCinemaDateIso()
            if (latestDate != currentDateKey) currentDateKey = latestDate
        }
    }

    // Selected item for detail modal & source bottom sheet
    var activeDetailItem by remember { mutableStateOf<TmdbItem?>(null) }
    var activeItemForSources by remember { mutableStateOf<TmdbItem?>(null) }
    var itemSources by remember { mutableStateOf<List<TorrentSource>>(emptyList()) }
    var isLoadingSources by remember { mutableStateOf(false) }
    var sourcesSearchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var localOfflineRefreshTrigger by remember { mutableIntStateOf(0) }
    var selectedOfflineMovieForOptions by remember { mutableStateOf<OfflineCinemaMovie?>(null) }
    var movieToDelete by remember { mutableStateOf<OfflineCinemaMovie?>(null) }
    var movieForDetails by remember { mutableStateOf<OfflineCinemaMovie?>(null) }

    LaunchedEffect(activeDetailItem, libraryOpenType) {
        onDetailStateChanged(activeDetailItem != null || libraryOpenType != null)
    }

    LaunchedEffect(MainActivity.openCinemaDeepLink.value) {
        val target = MainActivity.openCinemaDeepLink.value ?: return@LaunchedEffect
        MainActivity.openCinemaDeepLink.value = null
        val mediaType = target.first
        val id = target.second
        val isSeries = mediaType.equals("tv", ignoreCase = true)
        val item = repository.getItemById(isSeries, id)
        if (item != null) {
            activeDetailItem = item
        }
    }

    // Scan offline downloaded movies (keyed on status/path changes, not 400ms speed ticks)
    val offlineScanKey = remember(cinemaDownloadsMap) {
        cinemaDownloadsMap.values
            .sortedBy { it.id }
            .joinToString("|") { "${it.id}:${it.status}:${it.savePath.orEmpty()}" }
    }
    LaunchedEffect(refreshTrigger, offlineScanKey, localOfflineRefreshTrigger) {
        delay(200)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val list = mutableListOf<OfflineCinemaMovie>()
            val downloadDirs = listOfNotNull(
                com.example.ymediaplayer.mycinema.service.TorrentEngine.getDownloadDir(context),
                com.example.ymediaplayer.mycinema.service.TorrentEngine.getLegacyDownloadDir(context)
            ).distinctBy { it.absolutePath }
            val inProgressPaths = cinemaDownloadsMap.values.filter {
                it.status != com.example.ymediaplayer.mycinema.service.TorrentDownloadState.Status.FINISHED
            }.mapNotNull { it.savePath }.toSet()
            val inProgressIds = cinemaDownloadsMap.values.filter {
                it.status != com.example.ymediaplayer.mycinema.service.TorrentDownloadState.Status.FINISHED
            }.map { it.id.lowercase() }.toSet()

            for (downloadDir in downloadDirs) {
                if (downloadDir.exists() && downloadDir.isDirectory) {
                    downloadDir.walkTopDown().filter { file ->
                        file.isFile && file.length() > 0 &&
                        !file.name.endsWith(".part", ignoreCase = true) &&
                        (file.extension.equals("mp4", true) ||
                         file.extension.equals("mkv", true) ||
                         file.extension.equals("webm", true) ||
                         file.extension.equals("avi", true) ||
                         file.extension.equals("mov", true) ||
                         file.extension.equals("ts", true)) &&
                        com.example.ymediaplayer.mycinema.service.TorrentEngine.getActiveTorrent(file.absolutePath) == null &&
                        !inProgressPaths.contains(file.absolutePath) &&
                        !inProgressIds.any { file.name.lowercase().contains(it) }
                    }.forEach { file ->
                    val isExplicitlyCompleted = appPreferences.isCinemaDownloadCompleted(file.absolutePath) ||
                        cinemaDownloadsMap.values.any {
                            it.status == com.example.ymediaplayer.mycinema.service.TorrentDownloadState.Status.FINISHED &&
                            (it.savePath == file.absolutePath || it.title.equals(file.nameWithoutExtension, true))
                        }

                    val durationMs = try {
                        val retriever = android.media.MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(file.absolutePath)
                            retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        } finally {
                            try { retriever.release() } catch (_: Exception) {}
                        }
                    } catch (_: Exception) { 0L }

                    // Strict check: An offline movie must be fully completed and NOT an uncompleted sparse torrent file
                    if (!isExplicitlyCompleted || com.example.ymediaplayer.mycinema.service.TorrentEngine.isSparseUncompletedFile(file)) {
                        return@forEach
                    }

                    val sizeStr = com.example.ymediaplayer.mycinema.service.formatTorrentBytes(file.length())
                    val durStr = if (durationMs > 0) {
                        val totalSecs = durationMs / 1000
                        val hrs = totalSecs / 3600
                        val mins = (totalSecs % 3600) / 60
                        if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
                    } else ""

                    val cleanTitle = cleanMovieFileName(file.nameWithoutExtension)
                    var poster = appPreferences.getCinemaPoster(file.nameWithoutExtension)
                        ?: appPreferences.getCinemaPoster(file.name)
                        ?: appPreferences.getCinemaPoster(cleanTitle)

                    if (poster.isNullOrBlank() && cleanTitle.isNotBlank()) {
                        try {
                            val searchResults = repository.search(cleanTitle)
                            val match = searchResults.firstOrNull { !it.fullPosterUrl.isNullOrBlank() }
                            if (match != null && !match.fullPosterUrl.isNullOrBlank()) {
                                poster = match.fullPosterUrl
                                appPreferences.saveCinemaPoster(cleanTitle, poster)
                                appPreferences.saveCinemaPoster(file.nameWithoutExtension, poster)
                                appPreferences.saveCinemaPoster(file.name, poster)
                            }
                        } catch (_: Exception) {}
                    }

                    list.add(
                        OfflineCinemaMovie(
                            file = file,
                            title = if (cleanTitle.isNotBlank()) cleanTitle else file.nameWithoutExtension,
                            sizeFormatted = sizeStr,
                            durationFormatted = durStr,
                            durationMs = durationMs,
                            posterUrl = poster
                        )
                    )
                    }
                }
            }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                offlineMovies = list
                    .distinctBy { runCatching { it.file.canonicalPath }.getOrDefault(it.file.absolutePath) }
                    .sortedByDescending { it.file.lastModified() }
            }
        }
    }

    // Load initial feed concurrently with structured concurrency
    LaunchedEffect(refreshTrigger, currentDateKey) {
        val force = refreshTrigger > 0 || currentDateKey != lastFeedDateKey
        lastFeedDateKey = currentDateKey
        if (!force && recentlyReleased.isEmpty() && trendingMovies.isEmpty()) {
            repository.hydrateFeedCachesFromDisk()
            val memRecent = repository.getMemoryCachedRecentlyReleased()
            val memTrending = repository.getMemoryCachedTrendingMovies()
            val memIndia = repository.getMemoryCachedTrendingIndia()
            val memSeries = repository.getMemoryCachedTrendingSeries()
            if (memRecent.isNotEmpty() || memTrending.isNotEmpty()) {
                recentlyReleased = memRecent
                trendingMovies = memTrending
                trendingIndia = memIndia
                trendingSeries = memSeries
                isLoadingFeed = false
            }
        }
        isLoadingFeed = recentlyReleased.isEmpty() && trendingMovies.isEmpty()
        try {
            coroutineScope {
                val d1 = async { runCatching { repository.getRecentlyReleased(forceRefresh = force) }.getOrDefault(emptyList()) }
                val d2 = async { runCatching { repository.getTrendingMovies(forceRefresh = force) }.getOrDefault(emptyList()) }
                val d3 = async { runCatching { repository.getTrendingIndia(forceRefresh = force) }.getOrDefault(emptyList()) }
                val d4 = async { runCatching { repository.getTrendingSeries(forceRefresh = force) }.getOrDefault(emptyList()) }
                val d5 = async { runCatching { repository.getUpcomingMovies(filter = upcomingFilter, forceRefresh = force) }.getOrDefault(emptyList()) }

                recentlyReleased = d1.await()
                trendingMovies = d2.await()
                trendingIndia = d3.await()
                trendingSeries = d4.await()
                upcomingMovies = d5.await()
            }
        } finally {
            isLoadingFeed = false
        }
    }

    // Refetch upcoming when filter changes
    LaunchedEffect(upcomingFilter) {
        isLoadingUpcoming = true
        upcomingMovies = runCatching {
            repository.getUpcomingMovies(filter = upcomingFilter, forceRefresh = false)
        }.getOrDefault(emptyList())
        isLoadingUpcoming = false
    }

    // Debounced search
    LaunchedEffect(searchQuery) {
        val trimmed = searchQuery.trim()
        if (trimmed.isEmpty()) {
            searchResults = emptyList()
            isSearching = false
        } else {
            isSearching = true
            delay(350)
            searchResults = repository.search(trimmed)
            isSearching = false
            if (trimmed.length >= 2) {
                delay(550)
                appPreferences.addCinemaRecentSearch(trimmed)
                cinemaRecentSearches = appPreferences.getCinemaRecentSearches()
            }
        }
    }

    // Detail Modal trigger
    val onMovieCardClick: (TmdbItem) -> Unit = { item ->
        activeDetailItem = item
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = adaptive.contentMaxWidth)
                .fillMaxSize()
        ) {
            // Search Bar Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = adaptive.horizontalGutter, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .homeSearchSurface(searchQuery.isNotBlank()),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = c.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )

                    Spacer(Modifier.width(10.dp))

                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        textStyle = TextStyle(
                            color = c.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(c.accentBlue),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                val trimmed = searchQuery.trim()
                                if (trimmed.length >= 2) {
                                    appPreferences.addCinemaRecentSearch(trimmed)
                                    cinemaRecentSearches = appPreferences.getCinemaRecentSearches()
                                }
                                focusManager.clearFocus()
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { isCinemaSearchFocused = it.isFocused },
                        decorationBox = { innerTextField ->
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search movies, web series...",
                                    color = c.textSecondary.copy(alpha = 0.7f),
                                    fontSize = 14.sp
                                )
                            }
                            innerTextField()
                        }
                    )

                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                searchQuery = ""
                                focusManager.clearFocus()
                            },
                            modifier = Modifier
                                .size(28.dp)
                                .holdActionHint { "Clear movie search" }
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Clear",
                                tint = c.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isCinemaSearchFocused && searchQuery.isBlank() && cinemaRecentSearches.isNotEmpty()
            ) {
                RecentSearchHistoryRow(
                    recentSearches = cinemaRecentSearches,
                    onPickQuery = { term ->
                        searchQuery = term
                        appPreferences.addCinemaRecentSearch(term)
                        cinemaRecentSearches = appPreferences.getCinemaRecentSearches()
                    },
                    onDeleteQuery = { term ->
                        appPreferences.removeCinemaRecentSearch(term)
                        cinemaRecentSearches = appPreferences.getCinemaRecentSearches()
                    }
                )
            }

            // Genre Selector (Single row below search bar)
            val cinemaGenres = remember {
                listOf("All", "Comedy", "Action", "Romance", "Thrill", "Sci-Fi", "Horror", "Drama", "Animation", "Crime", "Adventure", "Fantasy", "Mystery", "Family")
            }
            val genreListState = androidx.compose.foundation.lazy.rememberLazyListState()

            LaunchedEffect(selectedGenreFilter) {
                val g = selectedGenreFilter
                if (!g.isNullOrBlank()) {
                    val idx = cinemaGenres.indexOfFirst { it.equals(g, ignoreCase = true) }
                    if (idx >= 0) {
                        genreListState.animateScrollToItem(idx)
                    }
                }
            }

            LazyRow(
                state = genreListState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(cinemaGenres, key = { it }) { genreName ->
                    val isAll = genreName.equals("All", ignoreCase = true)
                    val isSelected = if (isAll) {
                        selectedGenreFilter.isNullOrBlank()
                    } else {
                        selectedGenreFilter.equals(genreName, ignoreCase = true)
                    }

                    CinemaPillChip(
                        label = genreName,
                        isSelected = isSelected,
                        onClick = {
                            view.performHaptic(HapticType.LIGHT)
                            if (isAll) {
                                selectedGenreFilter = null
                            } else {
                                if (selectedGenreFilter.equals(genreName, ignoreCase = true)) {
                                    selectedGenreFilter = null
                                } else {
                                    selectedGenreFilter = genreName
                                }
                            }
                        }
                    )
                }
            }

            // Secondary Filters Row (Active when a genre is selected)
            AnimatedVisibility(
                visible = !selectedGenreFilter.isNullOrBlank() && searchQuery.isBlank(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        CinemaFilterOptionChip(
                            label = "🔥 Popular",
                            isSelected = genreSortFilter == "POPULAR",
                            onClick = {
                                view.performHaptic(HapticType.LIGHT)
                                genreSortFilter = "POPULAR"
                            }
                        )
                    }
                    item {
                        CinemaFilterOptionChip(
                            label = "📅 New to Old",
                            isSelected = genreSortFilter == "NEWEST",
                            onClick = {
                                view.performHaptic(HapticType.LIGHT)
                                genreSortFilter = "NEWEST"
                            }
                        )
                    }
                    item {
                        CinemaFilterOptionChip(
                            label = "⭐ Top Rated",
                            isSelected = genreSortFilter == "RATING",
                            onClick = {
                                view.performHaptic(HapticType.LIGHT)
                                genreSortFilter = "RATING"
                            }
                        )
                    }
                    item {
                        CinemaFilterOptionChip(
                            label = "🎬 Movies",
                            isSelected = genreTypeFilter == "MOVIE",
                            onClick = {
                                view.performHaptic(HapticType.LIGHT)
                                genreTypeFilter = if (genreTypeFilter == "MOVIE") "ALL" else "MOVIE"
                            }
                        )
                    }
                    item {
                        CinemaFilterOptionChip(
                            label = "📺 Series",
                            isSelected = genreTypeFilter == "TV",
                            onClick = {
                                view.performHaptic(HapticType.LIGHT)
                                genreTypeFilter = if (genreTypeFilter == "TV") "ALL" else "TV"
                            }
                        )
                    }
                }
            }

            // Main Content Area (Hoisted scroll states survive Search and Genre toggles)
            val feedListState = androidx.compose.foundation.lazy.rememberLazyListState()
            val searchGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
            val genreGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()

            if (searchQuery.isNotBlank()) {
                // Search Results Grid
                if (isSearching) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = c.accentBlue,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                } else if (searchResults.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No movies or shows found for \"$searchQuery\"",
                            color = c.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        state = searchGridState,
                        columns = GridCells.Adaptive(minSize = adaptive.posterGridMinWidth),
                        contentPadding = PaddingValues(start = adaptive.horizontalGutter, end = adaptive.horizontalGutter, top = 8.dp, bottom = 96.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (adaptive.isCompactNarrow) 8.dp else 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(searchResults, key = { idx, it -> "${idx}_${it.mediaType}_${it.id}" }) { _, item ->
                            MyCinemaCard(item = item, onClick = { onMovieCardClick(item) })
                        }
                    }
                }
            } else if (!selectedGenreFilter.isNullOrBlank()) {
                // Genre-specific Media Grid with active filters
                val currentGenre = selectedGenreFilter!!
                val displayedGenreItems = remember(genreRecommendations, genreSortFilter, genreTypeFilter) {
                    var items = genreRecommendations
                    if (genreTypeFilter == "MOVIE") {
                        items = items.filter { it.mediaType.equals("movie", ignoreCase = true) }
                    } else if (genreTypeFilter == "TV") {
                        items = items.filter { it.mediaType.equals("tv", ignoreCase = true) }
                    }
                    when (genreSortFilter) {
                        "NEWEST" -> items.sortedByDescending { it.releaseDate ?: it.firstAirDate ?: "" }
                        "RATING" -> items.sortedByDescending { it.voteAverage }
                        else -> items
                    }
                }

                if (isLoadingGenreRecommendations) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = c.accentBlue,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                } else if (displayedGenreItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "No titles found in $currentGenre",
                                color = c.textSecondary,
                                fontSize = 14.sp
                            )
                            if (genreTypeFilter != "ALL" || genreSortFilter != "POPULAR") {
                                Surface(
                                    onClick = {
                                        genreTypeFilter = "ALL"
                                        genreSortFilter = "POPULAR"
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = c.accentBlue.copy(alpha = 0.15f),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, c.accentBlue)
                                ) {
                                    Text(
                                        text = "Reset Filters",
                                        color = c.accentBlue,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${displayedGenreItems.size} ${currentGenre.uppercase()} TITLES",
                                color = c.textSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = "Show All Feed",
                                color = c.accentBlue,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        view.performHaptic(HapticType.LIGHT)
                                        selectedGenreFilter = null
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }

                        LazyVerticalGrid(
                            state = genreGridState,
                            columns = GridCells.Adaptive(minSize = adaptive.posterGridMinWidth),
                            contentPadding = PaddingValues(start = adaptive.horizontalGutter, end = adaptive.horizontalGutter, top = 6.dp, bottom = 96.dp),
                            horizontalArrangement = Arrangement.spacedBy(if (adaptive.isCompactNarrow) 8.dp else 10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(displayedGenreItems, key = { idx, it -> "genre_grid_${idx}_${it.mediaType}_${it.id}" }) { _, item ->
                                MyCinemaCard(item = item, onClick = { onMovieCardClick(item) })
                            }
                        }
                    }
                }
            } else {
                // Default Feed (Ordered: Downloaded & Offline -> Recently Released -> Trending -> Upcoming)
                LazyColumn(
                    state = feedListState,
                    modifier = Modifier.fillMaxSize().smoothFrameRate(LocalObservedRefreshRate.current),
                    contentPadding = PaddingValues(bottom = 100.dp)
                ) {
                    item(key = "cinema_top_anchor") { Spacer(Modifier.height(1.dp)) }
                    // 0. TOP: Downloaded & Offline Movies
                    if (offlineMovies.isNotEmpty()) {
                        item(key = "section_offline") {
                            SectionHeader(
                                title = "OFFLINE (${offlineMovies.size})",
                                titleColor = Color(0xFF00E676)
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(offlineMovies, key = { it.file.absolutePath }, contentType = { "offline_cinema_card" }) { movie ->
                                    OfflineMovieCinemaCard(
                                        movie = movie,
                                        onClick = { onPlayOfflineMovie(movie, offlineMovies) },
                                        onLongClick = { selectedOfflineMovieForOptions = movie },
                                        modifier = Modifier.width(movieCardWidth)
                                    )
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                        }
                    }

                    // 1. Recently Released (Movies & Web Series)
                    if (recentlyReleased.isNotEmpty()) {
                        item(key = "section_recently_released") {
                            SectionHeader(title = "🆕 RECENTLY RELEASED")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(recentlyReleased, key = { idx, item -> "recent_${idx}_${item.mediaType}_${item.id}" }, contentType = { _, _ -> "mycinema_card" }) { _, item ->
                                    MyCinemaCard(item = item, onClick = { onMovieCardClick(item) }, modifier = Modifier.width(movieCardWidth))
                                }
                            }
                        }
                    }

                    // 2. Trending Worldwide
                    if (trendingMovies.isNotEmpty()) {
                        item(key = "section_trending_movies") {
                            Spacer(Modifier.height(18.dp))
                            SectionHeader(title = "🔥 TRENDING MOVIES")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(trendingMovies, key = { idx, item -> "trend_m_${idx}_${item.id}" }, contentType = { _, _ -> "mycinema_card" }) { _, item ->
                                    MyCinemaCard(item = item, onClick = { onMovieCardClick(item) }, modifier = Modifier.width(movieCardWidth))
                                }
                            }
                        }
                    }

                    // 3. Popular in India
                    if (trendingIndia.isNotEmpty()) {
                        item(key = "section_trending_india") {
                            Spacer(Modifier.height(18.dp))
                            SectionHeader(title = "🇮🇳 POPULAR IN INDIA")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(trendingIndia, key = { idx, item -> "trend_in_${idx}_${item.id}" }, contentType = { _, _ -> "mycinema_card" }) { _, item ->
                                    MyCinemaCard(item = item, onClick = { onMovieCardClick(item) }, modifier = Modifier.width(movieCardWidth))
                                }
                            }
                        }
                    }

                    // 4. Trending Series
                    if (trendingSeries.isNotEmpty()) {
                        item(key = "section_trending_series") {
                            Spacer(Modifier.height(18.dp))
                            SectionHeader(title = "📺 TOP WEB SERIES")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(trendingSeries, key = { idx, item -> "trend_s_${idx}_${item.id}" }, contentType = { _, _ -> "mycinema_card" }) { _, item ->
                                    MyCinemaCard(item = item, onClick = { onMovieCardClick(item) }, modifier = Modifier.width(movieCardWidth))
                                }
                            }
                        }
                    }

                    // 5. Upcoming Movies
                    item(key = "section_upcoming") {
                        Spacer(Modifier.height(18.dp))
                        SectionHeader(title = "📅 UPCOMING MOVIES")

                        if (isLoadingUpcoming) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = c.accentBlue, modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                            }
                        } else if (upcomingMovies.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = "No upcoming movies found after today",
                                    color = c.textSecondary,
                                    fontSize = 12.5.sp
                                )
                            }
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(upcomingMovies, key = { idx, item -> "upcoming_${idx}_${item.id}" }) { _, item ->
                                    MyCinemaCard(
                                        item = item,
                                        onClick = { onMovieCardClick(item) },
                                        showReleaseDate = true,
                                        modifier = Modifier.width(movieCardWidth)
                                    )
                                }
                            }
                        }
                    }

                    if (isLoadingFeed && recentlyReleased.isEmpty() && trendingMovies.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(280.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = c.accentBlue, modifier = Modifier.size(32.dp))
                            }
                        }
                    }
                }
            }
        }

        // Movie Detail Modal Window
        AnimatedVisibility(
            visible = activeDetailItem != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            activeDetailItem?.let { item ->
                MyCinemaDetailModal(
                    item = item,
                    repository = repository,
                    onDismiss = { activeDetailItem = null },
                    onChooseSource = { targetItem ->
                        activeItemForSources = targetItem
                        itemSources = emptyList()
                        isLoadingSources = true
                        sourcesSearchJob?.cancel()
                        sourcesSearchJob = coroutineScope.launch {
                            try {
                                repository.getSourcesFlow(targetItem).collect { progressiveSources ->
                                    itemSources = progressiveSources
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                AppToast.show(context, "Could not load sources: ${e.message ?: "network error"}")
                            } finally {
                                isLoadingSources = false
                            }
                        }
                    },
                    onOpenMovie = { prevMovie ->
                        activeDetailItem = prevMovie
                    },
                    onGenreClick = { clickedGenre ->
                        searchQuery = ""
                        selectedGenreFilter = clickedGenre
                        activeDetailItem = null
                    }
                )
            }
        }

        // Cinema Library Modal (Favorites & Watchlist)
        AnimatedVisibility(
            visible = libraryOpenType != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            libraryOpenType?.let { tab ->
                MyCinemaLibraryModal(
                    initialTab = tab,
                    onDismiss = onCloseLibrary,
                    onItemClick = { item ->
                        activeDetailItem = item
                    }
                )
            }
        }

        // Torrent Sources Sheet
        activeItemForSources?.let { item ->
            TorrentSourcesBottomSheet(
                item = item,
                sources = itemSources,
                isLoading = isLoadingSources,
                onDismiss = { 
                    activeItemForSources = null
                    sourcesSearchJob?.cancel()
                },
                onStreamClick = { source, requestedAudioLanguage ->
                    onStreamSource(item, source, requestedAudioLanguage)
                },
                onDownloadClick = { source ->
                    onDownloadSource(item, source)
                }
            )
        }

        // Offline Movie Options Bottom Sheet (Long Press)
        selectedOfflineMovieForOptions?.let { movie ->
            OfflineMovieOptionsBottomSheet(
                movie = movie,
                onDismiss = { selectedOfflineMovieForOptions = null },
                onPlay = {
                    selectedOfflineMovieForOptions = null
                    onPlayOfflineMovie(movie, offlineMovies)
                },
                onShare = {
                    selectedOfflineMovieForOptions = null
                    try {
                        val contentUri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.provider",
                            movie.file
                        )
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "video/*"
                            putExtra(Intent.EXTRA_STREAM, contentUri)
                            putExtra(Intent.EXTRA_TEXT, movie.title)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Movie File"))
                    } catch (e: Exception) {
                        com.example.ymediaplayer.ui.AppToast.show(context, "Could not share: ${e.message}")
                    }
                },
                onShowInfo = {
                    selectedOfflineMovieForOptions = null
                    movieForDetails = movie
                },
                onDelete = {
                    selectedOfflineMovieForOptions = null
                    movieToDelete = movie
                }
            )
        }

        // Delete Confirmation Dialog
        movieToDelete?.let { movie ->
            AlertDialog(
                onDismissRequest = { movieToDelete = null },
                title = {
                    Text("Delete Movie?", fontWeight = FontWeight.Bold, color = c.textPrimary)
                },
                text = {
                    Text(
                        "Are you sure you want to permanently delete \"${movie.title}\"?\nThis will free up ${movie.sizeFormatted} of storage.",
                        color = c.textSecondary,
                        fontSize = 13.5.sp
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val target = movie
                            movieToDelete = null
                            coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                var deleted = false
                                try {
                                    val hash = com.example.ymediaplayer.mycinema.service.TorrentEngine.getActiveTorrent(target.file.absolutePath)
                                    if (hash != null) {
                                        com.example.ymediaplayer.mycinema.service.TorrentEngine.cancel(hash)
                                    }
                                    if (target.file.exists()) {
                                        check(target.file.delete()) { "Could not delete file" }
                                    }
                                    deleted = true
                                    com.example.ymediaplayer.data.VideoRepository.invalidateCache()
                                    try {
                                        appPreferences.removeCinemaDownloadCompleted(target.file.absolutePath)
                                    } catch (_: Exception) {}
                                    val parent = target.file.parentFile
                                    val baseDownloadDir = com.example.ymediaplayer.mycinema.service.TorrentEngine.getDownloadDir(context)
                                    if (parent != null && parent != baseDownloadDir && parent.isDirectory && parent.listFiles()?.isEmpty() == true) {
                                        parent.delete()
                                    }
                                } catch (_: Exception) {}
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                    localOfflineRefreshTrigger++
                                    com.example.ymediaplayer.ui.AppToast.show(
                                        context,
                                        if (deleted) "Deleted: ${target.title}" else "Could not delete: ${target.title}"
                                    )
                                }
                            }
                        }
                    ) {
                        Text("Delete", color = Color(0xFFFF5252), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { movieToDelete = null }) {
                        Text("Cancel", color = c.textSecondary)
                    }
                },
                containerColor = c.cardBgElevated,
                shape = RoundedCornerShape(20.dp)
            )
        }

        // Movie Details Dialog
        movieForDetails?.let { movie ->
            AlertDialog(
                onDismissRequest = { movieForDetails = null },
                title = {
                    Text("Movie Details", fontWeight = FontWeight.Bold, color = c.textPrimary)
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OfflineDetailRow("Title", movie.title)
                        OfflineDetailRow("File Name", movie.file.name)
                        OfflineDetailRow("File Size", movie.sizeFormatted)
                        if (movie.durationFormatted.isNotEmpty()) {
                            OfflineDetailRow("Duration", movie.durationFormatted)
                        }
                        OfflineDetailRow("Format", movie.file.extension.uppercase())
                        OfflineDetailRow("Path", movie.file.absolutePath)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { movieForDetails = null }) {
                        Text("Close", color = c.accentBlue, fontWeight = FontWeight.Bold)
                    }
                },
                containerColor = c.cardBgElevated,
                shape = RoundedCornerShape(20.dp)
            )
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    titleColor: Color? = null
) {
    val c = LocalAppColors.current
    Text(
        text = title,
        color = titleColor ?: c.textSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 16.dp, bottom = 10.dp)
    )
}

@Composable
private fun MyCinemaCard(
    item: TmdbItem,
    onClick: () -> Unit,
    showReleaseDate: Boolean = false,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val poster = remember(context, item.fullPosterUrl) {
        ImageRequest.Builder(context).data(item.fullPosterUrl).crossfade(180).build()
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.67f)
                .clip(RoundedCornerShape(12.dp))
                .background(c.cardBgElevated)
                .border(1.dp, c.glassBorder, RoundedCornerShape(12.dp))
        ) {
            Icon(
                Icons.Rounded.Theaters,
                contentDescription = null,
                tint = c.textSecondary.copy(alpha = 0.25f),
                modifier = Modifier.align(Alignment.Center).size(32.dp)
            )
            AsyncImage(
                model = poster,
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Top Badges (Type & Rating)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Type badge: Web Series or Movie
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (item.isSeries) Color(0xFF6A1B9A).copy(alpha = 0.85f)
                            else Color.Black.copy(alpha = 0.75f)
                        )
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (item.isSeries) "📺 SERIES" else "🎬 MOVIE",
                        color = Color.White,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Rating badge
                if (item.voteAverage > 0) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFFE50914).copy(alpha = 0.9f))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "★ ${item.ratingFormatted}",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Bottom Release Date Banner (for upcoming movies)
            if (showReleaseDate && item.formattedReleaseDate.isNotEmpty()) {
                val isOtt = item.ottPlatformHint != null && item.ottPlatformHint != "Theatres"
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(if (isOtt) Color(0xFF0277BD).copy(alpha = 0.90f) else Color.Black.copy(alpha = 0.85f))
                        .padding(vertical = 3.5.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isOtt) "📺 ${item.ottPlatformHint} • ${item.formattedReleaseDate}" else "🎬 Theatres • ${item.formattedReleaseDate}",
                        color = if (isOtt) Color(0xFFE1F5FE) else Color(0xFFFFD54F),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Text(
            text = item.displayName,
            color = c.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (item.displayYear.isNotEmpty()) {
                Text(
                    text = item.displayYear,
                    color = c.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            if (item.isSeries) {
                Text(
                    text = "• Web Series",
                    color = Color(0xFFCE93D8),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OfflineMovieCinemaCard(
    movie: OfflineCinemaMovie,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier.width(128.dp)
) {
    val c = LocalAppColors.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = LocalView.current

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    view.performHaptic(HapticType.LIGHT)
                    onLongClick()
                }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.67f)
                .clip(RoundedCornerShape(12.dp))
                .background(c.cardBgElevated)
                .border(1.dp, c.glassBorder, RoundedCornerShape(12.dp))
        ) {
            val thumbModel = remember(movie.file.absolutePath, movie.posterUrl) {
                if (!movie.posterUrl.isNullOrBlank()) {
                    movie.posterUrl
                } else {
                    buildVideoThumbnailRequest(context, android.net.Uri.fromFile(movie.file), movie.durationMs)
                }
            }

            AsyncImage(
                model = thumbModel,
                contentDescription = movie.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Play icon overlay
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = "Play",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Bottom size & duration banner
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.82f))
                    .padding(vertical = 3.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (movie.durationFormatted.isNotEmpty()) "${movie.sizeFormatted} • ${movie.durationFormatted}" else movie.sizeFormatted,
                    color = Color.White,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        Text(
            text = movie.title,
            color = c.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Text(
            text = "Offline Movie",
            color = Color(0xFF00E676).copy(alpha = 0.85f),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun CinemaPillChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    val background by animateColorAsState(
        if (isSelected) c.accentBlue.copy(alpha = if (c.isDark) 0.25f else 0.16f)
        else c.cardBgElevated,
        tween(220, easing = FastOutSlowInEasing), label = "cinemaGenreBackground"
    )
    val foreground by animateColorAsState(
        if (isSelected) c.accentBlue else c.textSecondary,
        tween(220), label = "cinemaGenreForeground"
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .heightIn(min = 44.dp)
            .holdActionHint {
                if (isSelected) "Filtering MYCinema by $label (Active)"
                else "Filter MYCinema by $label"
            },
        color = background,
        border = if (isSelected) {
            androidx.compose.foundation.BorderStroke(1.3.dp, c.accentBlue)
        } else {
            androidx.compose.foundation.BorderStroke(1.dp, c.glassBorder)
        },
        shadowElevation = 0.dp
    ) {
        Text(
            text = label,
            color = foreground,
            fontSize = 12.5.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                .wrapContentHeight(Alignment.CenterVertically)
        )
    }
}

@Composable
private fun CinemaFilterOptionChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    val background by animateColorAsState(
        if (isSelected) c.accentBlue.copy(alpha = if (c.isDark) 0.28f else 0.18f)
        else c.cardBgElevated,
        tween(220, easing = FastOutSlowInEasing), label = "cinemaFilterBackground"
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .heightIn(min = 40.dp)
            .holdActionHint {
                if (isSelected) "Movie filter $label is active"
                else "Sort/filter MYCinema by $label"
            },
        color = background,
        border = if (isSelected) {
            androidx.compose.foundation.BorderStroke(1.2.dp, c.accentBlue)
        } else {
            androidx.compose.foundation.BorderStroke(1.dp, c.glassBorder.copy(alpha = 0.6f))
        }
    ) {
        Text(
            text = label,
            color = if (isSelected) c.accentBlue else c.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                .wrapContentHeight(Alignment.CenterVertically)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OfflineMovieOptionsBottomSheet(
    movie: OfflineCinemaMovie,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onShowInfo: () -> Unit,
    onDelete: () -> Unit
) {
    val c = LocalAppColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = c.dropdownBg,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(c.textSecondary.copy(alpha = 0.4f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            // Header: Poster + Title + Details
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 54.dp, height = 76.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.cardBgElevated)
                        .border(1.dp, c.glassBorder, RoundedCornerShape(10.dp))
                ) {
                    val thumb = movie.posterUrl ?: movie.file
                    AsyncImage(
                        model = thumb,
                        contentDescription = movie.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = movie.title,
                        color = c.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (movie.durationFormatted.isNotEmpty()) "${movie.sizeFormatted} • ${movie.durationFormatted}" else movie.sizeFormatted,
                        color = Color(0xFF00E676),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = movie.file.name,
                        color = c.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = c.glassBorder, thickness = 1.dp)
            Spacer(Modifier.height(8.dp))

            // Action: Play
            OfflineActionRow(
                icon = Icons.Rounded.PlayArrow,
                title = "Play Movie",
                subtitle = "Watch in video player",
                iconColor = c.accentBlue,
                onClick = onPlay
            )

            // Action: Share
            OfflineActionRow(
                icon = Icons.Rounded.Share,
                title = "Share Movie File",
                subtitle = "Send via WhatsApp, Bluetooth, Nearby Share",
                iconColor = Color(0xFF29B6F6),
                onClick = onShare
            )

            // Action: File Details
            OfflineActionRow(
                icon = Icons.Rounded.Info,
                title = "File Details",
                subtitle = "Size, format, storage location",
                iconColor = Color(0xFFFFB74D),
                onClick = onShowInfo
            )

            // Action: Delete
            OfflineActionRow(
                icon = Icons.Rounded.Delete,
                title = "Delete File",
                subtitle = "Remove from device and free up ${movie.sizeFormatted}",
                iconColor = Color(0xFFFF5252),
                titleColor = Color(0xFFFF5252),
                onClick = onDelete
            )

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun OfflineActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconColor: Color,
    titleColor: Color? = null,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconColor,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = titleColor ?: c.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = c.textSecondary,
                fontSize = 11.5.sp
            )
        }
    }
}

@Composable
private fun OfflineDetailRow(label: String, value: String) {
    val c = LocalAppColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = label, color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Text(text = value, color = c.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
    }
}
