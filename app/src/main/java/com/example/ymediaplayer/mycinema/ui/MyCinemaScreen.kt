package com.example.ymediaplayer.mycinema.ui

import android.content.Intent
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.widget.Toast
import com.example.ymediaplayer.MainActivity
import com.example.ymediaplayer.ui.AppToast
import com.example.ymediaplayer.ui.ExpandableModalBottomSheet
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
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
import com.example.ymediaplayer.mycinema.data.CinemaBrowse
import com.example.ymediaplayer.mycinema.data.CinemaFeed
import com.example.ymediaplayer.mycinema.data.CinemaMediaFilter
import com.example.ymediaplayer.mycinema.data.CinemaSort
import com.example.ymediaplayer.mycinema.data.currentCinemaDateIso
import com.example.ymediaplayer.mycinema.service.completedCinemaFiles
import com.example.ymediaplayer.mycinema.service.completedCinemaRevision
import com.example.ymediaplayer.mycinema.service.notifyCompletedCinemaChanged
import com.example.ymediaplayer.theme.LocalAppColors
import com.example.ymediaplayer.ui.LocalObservedRefreshRate
import com.example.ymediaplayer.ui.homeSearchSurface
import com.example.ymediaplayer.ui.bounceClick
import com.example.ymediaplayer.ui.buildVideoThumbnailRequest
import com.example.ymediaplayer.ui.smoothFrameRate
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
    var isCinemaSearchFocused by remember { mutableStateOf(false) }
    var cinemaRecentSearches by remember { mutableStateOf(appPreferences.getCinemaRecentSearches()) }

    var offlineMovies by remember { mutableStateOf<List<OfflineCinemaMovie>>(emptyList()) }
    val cinemaDownloadsMap by com.example.ymediaplayer.mycinema.service.TorrentEngine.downloads.collectAsState()

    var selectedGenreFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var genreSortFilter by rememberSaveable { mutableStateOf(CinemaSort.POPULAR) }
    var genreTypeFilter by rememberSaveable { mutableStateOf(CinemaMediaFilter.ALL) }
    var searchYear by rememberSaveable { mutableStateOf<Int?>(null) }
    var genreYear by rememberSaveable { mutableStateOf<Int?>(null) }
    var currentDateKey by remember { mutableStateOf(currentCinemaDateIso()) }

    val feedRows = remember(repository) {
        CinemaFeed.entries.associateWith { section -> CinemaFeedRowState(repository.cachedFeed(section)) }
    }
    for ((section, row) in feedRows) {
        key(section) {
            LaunchedEffect(repository, refreshTrigger, currentDateKey, row.retry) {
                val force = refreshTrigger > 0 || row.retry > 0 || row.date != currentDateKey
                row.date = currentDateKey
                row.loading = true
                row.error = null
                try {
                    repository.hydrateFeedCachesFromDisk()
                    row.items = repository.cachedFeed(section)
                    row.items = repository.getFeed(section, force)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    row.error = cinemaLoadError(context)
                } finally {
                    row.loading = false
                }
            }
        }
    }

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
    val completedRevision by completedCinemaRevision.collectAsState()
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
    LaunchedEffect(refreshTrigger, offlineScanKey, completedRevision) {
        delay(200)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val files = completedCinemaFiles(context, cinemaDownloadsMap.values)
            val previouslyShown = offlineMovies.associateBy { it.file.absolutePath }
            val localRows = files.map { file ->
                val cleanTitle = cleanMovieFileName(file.nameWithoutExtension)
                previouslyShown[file.absolutePath] ?: OfflineCinemaMovie(
                    file, cleanTitle.ifBlank { file.nameWithoutExtension },
                    com.example.ymediaplayer.mycinema.service.formatTorrentBytes(file.length()), ""
                )
            }
            offlineMovies = localRows
            val list = mutableListOf<OfflineCinemaMovie>()
            for (file in files) {
                val durationMs = try {
                    val retriever = android.media.MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(file.absolutePath)
                        retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    } finally {
                        try { retriever.release() } catch (_: Exception) {}
                    }
                } catch (_: Exception) { 0L }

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
                        val match = searchResults.singleOrNull {
                            it.baseDisplayName.equals(cleanTitle, ignoreCase = true)
                        }
                        if (match != null && !match.fullPosterUrl.isNullOrBlank()) {
                            poster = match.fullPosterUrl
                            appPreferences.saveCinemaPoster(file.nameWithoutExtension, poster)
                            appPreferences.saveCinemaPoster(file.name, poster)
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    }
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
            offlineMovies = list
        }
    }

    val request = when {
        searchQuery.isNotBlank() -> CinemaBrowse(query = searchQuery.trim(), year = searchYear)
        selectedGenreFilter != null -> CinemaBrowse(
            genre = selectedGenreFilter, year = genreYear, sort = genreSortFilter, media = genreTypeFilter
        )
        else -> null
    }
    val browse = remember(repository, request) { CinemaBrowseState() }
    LaunchedEffect(browse, browse.loadTrigger) {
        val filters = request ?: return@LaunchedEffect
        browse.loading = true
        browse.error = null
        try {
            val cursor = browse.nextPages
            if (cursor == null && filters.query.isNotEmpty() && browse.loadTrigger == 0) delay(350)
            val page = repository.browse(filters, cursor)
            val merged = (browse.items + page.items).distinctBy { it.isSeries to it.id }
            browse.items = if (filters.genre == null) merged else filters.sort.order(merged)
            browse.nextPages = page.nextPages
            if (cursor == null && filters.query.length >= 2) {
                appPreferences.addCinemaRecentSearch(filters.query)
                cinemaRecentSearches = appPreferences.getCinemaRecentSearches()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            browse.error = cinemaLoadError(context)
        } finally {
            browse.loading = false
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
                                    genreSortFilter = CinemaSort.POPULAR
                                    genreTypeFilter = CinemaMediaFilter.ALL
                                    genreYear = null
                                    selectedGenreFilter = genreName
                                }
                            }
                        }
                    )
                }
            }

            if (request != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (request.genre != null) {
                        CinemaDropdown(genreSortFilter.label, "Sort titles", CinemaSort.entries, { it.label }) { genreSortFilter = it }
                        CinemaDropdown(genreTypeFilter.label, "Media type", CinemaMediaFilter.entries, { it.label }) { genreTypeFilter = it }
                    }
                    val years = remember(currentDateKey) {
                        listOf(null) + ((currentDateKey.take(4).toInt() + 5) downTo 1888).toList()
                    }
                    CinemaDropdown(request.year?.toString() ?: "Any year", "Release year", years, { it?.toString() ?: "Any year" }) {
                        if (request.genre == null) searchYear = it else genreYear = it
                    }
                }
            }

            val feedListState = androidx.compose.foundation.lazy.rememberLazyListState()
            if (request != null) {
                LazyVerticalGrid(
                    state = key(request) { androidx.compose.foundation.lazy.grid.rememberLazyGridState() },
                    columns = GridCells.Adaptive(minSize = adaptive.posterGridMinWidth),
                    contentPadding = PaddingValues(start = adaptive.horizontalGutter, end = adaptive.horizontalGutter, top = 8.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (adaptive.isCompactNarrow) 8.dp else 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f)
                ) {
                    items(browse.items, key = { "${it.isSeries}_${it.id}" }) { item ->
                        MyCinemaCard(item = item, onClick = { onMovieCardClick(item) })
                    }
                    item(key = "browse_status", span = { GridItemSpan(maxLineSpan) }) {
                        when {
                            browse.error != null -> CinemaLoadNotice(browse.error.orEmpty(), onRetry = { browse.loadTrigger++ })
                            browse.loading -> CinemaLoadNotice(if (browse.items.isEmpty()) "Loading titles…" else "Loading more titles…", loading = true)
                            browse.nextPages?.isNotEmpty() == true && browse.items.isEmpty() -> {
                                TextButton(onClick = { browse.loadTrigger++ }) { Text("Load more results") }
                            }
                            browse.nextPages?.isNotEmpty() == true -> {
                                val next = browse.nextPages
                                LaunchedEffect(browse, next) { browse.loadTrigger++ }
                                CinemaLoadNotice("Loading more titles…", loading = true)
                            }
                            browse.items.isEmpty() -> CinemaLoadNotice(
                                if (request.genre != null) "No ${request.genre.lowercase()} titles match these filters"
                                else "No movies or series match this search"
                            )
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

                    for ((section, row) in feedRows) {
                        item(key = section.cacheKey) {
                            Spacer(Modifier.height(12.dp))
                            SectionHeader(title = section.title)
                            if (row.items.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(row.items, key = { "${it.isSeries}_${it.id}" }, contentType = { "mycinema_card" }) { item ->
                                        MyCinemaCard(
                                            item = item,
                                            onClick = { onMovieCardClick(item) },
                                            showReleaseDate = section == CinemaFeed.UPCOMING,
                                            showPremiereDate = section == CinemaFeed.RECENT,
                                            modifier = Modifier.width(movieCardWidth)
                                        )
                                    }
                                }
                            }

                            when {
                                row.error != null -> CinemaLoadNotice(row.error.orEmpty(), onRetry = { row.retry++ })
                                row.loading && row.items.isEmpty() -> CinemaLoadNotice("Loading…", loading = true)
                                row.items.isEmpty() -> CinemaLoadNotice("No titles currently listed")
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
                        genreSortFilter = CinemaSort.POPULAR
                        genreTypeFilter = CinemaMediaFilter.ALL
                        genreYear = null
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
                                    notifyCompletedCinemaChanged()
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
    showPremiereDate: Boolean = false,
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
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.85f))
                        .padding(vertical = 3.5.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.formattedReleaseDate,
                        color = Color(0xFFFFD54F),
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
            val dateLabel = if (showPremiereDate) item.formattedReleaseDate else item.displayYear
            if (dateLabel.isNotEmpty()) {
                Text(
                    text = dateLabel,
                    color = c.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            if (item.isSeries && !showPremiereDate) {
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

private class CinemaFeedRowState(initial: List<TmdbItem>) {
    var items by mutableStateOf(initial)
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    var retry by mutableIntStateOf(0)
    var date = currentCinemaDateIso()
}

private class CinemaBrowseState {
    var items by mutableStateOf<List<TmdbItem>>(emptyList())
    var nextPages by mutableStateOf<Map<String, Int>?>(null)
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    var loadTrigger by mutableIntStateOf(0)
}

internal fun cinemaLoadError(context: Context): String {
    val connectivity = context.getSystemService(ConnectivityManager::class.java)
    val capabilities = connectivity?.getNetworkCapabilities(connectivity.activeNetwork)
    return if (capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true) {
        "You're offline. Check your connection."
    } else {
        "Couldn't load from TMDB. Try again."
    }
}

@Composable
internal fun CinemaLoadNotice(message: String, loading: Boolean = false, onRetry: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (loading) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        Text(message, color = LocalAppColors.current.textSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        if (onRetry != null) TextButton(onClick = onRetry) { Text("Retry") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> CinemaDropdown(label: String, description: String, options: List<T>, optionLabel: (T) -> String, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
            Text(label, fontSize = 12.sp, maxLines = 1)
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = description, modifier = Modifier.size(16.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 280.dp)) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    }
                )
            }
        }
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

    ExpandableModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = c.dropdownBg,
        dragHandleTint = c.textSecondary.copy(alpha = 0.4f)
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
