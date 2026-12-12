package com.example.ymediaplayer.ui

import android.app.Activity
import android.content.Intent
import com.example.ymediaplayer.MainActivity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.unit.TextUnit
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.video.VideoFrameDecoder
import com.example.ymediaplayer.data.*
import com.example.ymediaplayer.theme.LocalAppColors
import com.example.ymediaplayer.theme.LocalThemeController
import com.example.ymediaplayer.service.MusicService
import com.example.ymediaplayer.update.UpdateManager
import com.example.ymediaplayer.mycinema.ui.MyCinemaScreen
import com.example.ymediaplayer.mycinema.ui.StreamBufferingDialog
import com.example.ymediaplayer.mycinema.ui.MyCinemaDownloadsModal
import com.example.ymediaplayer.mycinema.service.TorrentEngine
import com.example.ymediaplayer.mycinema.service.TorrentDownloadService
import com.example.ymediaplayer.mycinema.service.TorrentDownloadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.absoluteValue

data class CinemaStreamSession(
    val hash: String,
    val title: String,
    val posterUrl: String?
)

internal object HomeVideoScrollMemory {
    var savedAnchorKey: String? = null
    var savedIndex: Int = 0
    var savedOffset: Int = 0
    var pendingRestoreOnReturn: Boolean = false
    var cachedFoldersSnapshot: List<VideoFolder> = emptyList()

    fun saveForNavigation(listState: androidx.compose.foundation.lazy.LazyListState, folders: List<VideoFolder>) {
        savedIndex = listState.firstVisibleItemIndex
        savedOffset = listState.firstVisibleItemScrollOffset
        savedAnchorKey = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.key?.toString()
        if (folders.isNotEmpty()) {
            cachedFoldersSnapshot = folders
        }
        pendingRestoreOnReturn = true
    }

    fun clearPendingRestore() {
        pendingRestoreOnReturn = false
    }

    fun reset() {
        savedAnchorKey = null
        savedIndex = 0
        savedOffset = 0
        pendingRestoreOnReturn = false
        cachedFoldersSnapshot = emptyList()
    }
}

internal fun resolveVideoListItemKeys(
    displayFolders: List<VideoFolder>,
    hasRecentlyAdded: Boolean,
    hasContinueWatching: Boolean,
    isGridView: Boolean,
    gridColumns: Int = 2,
    listColumns: Int = 1
): List<String> = buildList {
    add("video_top_anchor")
    if (hasRecentlyAdded) {
        add("hdr_recent")
        add("row_recent")
    }
    if (hasContinueWatching) {
        add("hdr_cw")
    }
    add("hdr_folders")
    if (isGridView) {
        displayFolders.chunked(gridColumns.coerceAtLeast(1)).forEach { add("chunk_${it.first().id}") }
    } else if (listColumns > 1) {
        displayFolders.chunked(listColumns).forEach { add("folder_row_${it.first().id}") }
    } else {
        displayFolders.forEach { add("folder_${it.id}") }
    }
}

internal fun resolveRestoredScrollTarget(
    savedKey: String?,
    savedIndex: Int,
    savedOffset: Int,
    currentKeys: List<String>
): Pair<Int, Int> {
    if (currentKeys.isEmpty()) return 0 to 0
    if (savedIndex <= 0 && savedOffset <= 0) return 0 to 0
    val keyIdx = if (!savedKey.isNullOrBlank()) currentKeys.indexOf(savedKey) else -1
    val targetIdx = if (keyIdx >= 0) keyIdx else savedIndex.coerceIn(0, currentKeys.lastIndex)
    return targetIdx to savedOffset.coerceAtLeast(0)
}

internal fun computeDisplayVideoFolders(
    allFolders: List<VideoFolder>,
    searchQuery: String,
    sortOrder: SortOrder,
    activeChip: String?,
    favorites: Set<String>,
    pinnedIds: Set<String>
): List<VideoFolder> {
    var filteredFolders = allFolders
    if (activeChip == "Downloader") {
        filteredFolders = filteredFolders.filter { it.name.contains("Download", ignoreCase = true) }
    } else if (activeChip == "Favorites") {
        filteredFolders = filteredFolders.mapNotNull { folder ->
            val favVideos = folder.videos.filter { favorites.contains(it.uri.toString()) }
            if (favVideos.isNotEmpty()) folder.copy(videos = favVideos) else null
        }
    }
    var processed = filteredFolders.mapNotNull { folder ->
        val filteredVideos = folder.videos.filter {
            it.title.contains(searchQuery, ignoreCase = true)
        }.sortVideosWithOrder(sortOrder)
        if (filteredVideos.isNotEmpty() || folder.name.contains(searchQuery, ignoreCase = true)) {
            folder.copy(videos = filteredVideos)
        } else null
    }.sortFoldersWithOrder(sortOrder)

    if (searchQuery.isEmpty() && activeChip == null) {
        val allVideosList = allFolders.flatMap { it.videos }.distinctBy { it.id }.sortVideosWithOrder(sortOrder)
        val favList = allFolders.flatMap { it.videos }.distinctBy { it.id }.filter { favorites.contains(it.uri.toString()) }.sortVideosWithOrder(sortOrder)
        val topFolders = mutableListOf<VideoFolder>()
        if (allVideosList.isNotEmpty()) {
            topFolders.add(VideoFolder(id = "all_videos", name = "All Videos", videos = allVideosList))
        }
        if (favList.isNotEmpty()) {
            topFolders.add(VideoFolder(id = "favorites", name = "Favorites", videos = favList))
        }
        processed = topFolders + processed
    }
    if (pinnedIds.isNotEmpty()) {
        val topF = processed.filter { it.id == "all_videos" || it.id == "favorites" }
        val otherF = processed.filter { it.id != "all_videos" && it.id != "favorites" }
        val pinned = otherF.filter { pinnedIds.contains(it.id) }
        val unpinned = otherF.filter { !pinnedIds.contains(it.id) }
        processed = topF + pinned + unpinned
    }
    return processed
}

internal fun computeHomeVideoShelves(
    allUniqueVideos: List<VideoItem>,
    appPreferences: AppPreferences
): Pair<List<VideoItem>, List<VideoItem>> {
    val recent = if (!appPreferences.isShowRecentlyAdded() || allUniqueVideos.isEmpty()) {
        emptyList()
    } else {
        val excludeSec = appPreferences.getExcludeShortClipsSeconds()
        val hidden = appPreferences.getHiddenHomeVideos(VideoHomeSection.RECENTLY_ADDED)
        allUniqueVideos.filter { video ->
            video.uri.toString() !in hidden &&
                (video.isDownloading || excludeSec == 0 || video.duration >= excludeSec * 1000L)
        }.sortedWith(
            compareByDescending<VideoItem> { it.dateAdded }.thenByDescending { it.id }
        )
    }

    val cw = if (!appPreferences.isShowContinueWatching()) {
        emptyList()
    } else {
        val limit = appPreferences.getContinueWatchingLimit()
        val playedUris = appPreferences.getPlayedUris()
        val playedOrder = playedUris.mapIndexed { index, uri -> uri to index }.toMap()

        val allKnownVideos = allUniqueVideos.toMutableList()
        val existingUris = allUniqueVideos.map { it.uri.toString() }.toSet()
        for (uriStr in playedUris) {
            if (!existingUris.contains(uriStr)) {
                val savedTitle = appPreferences.getSavedVideoTitle(uriStr)
                val isMyCinema = savedTitle != null || uriStr.contains("MYCinema", ignoreCase = true) || uriStr.startsWith("http")
                if (isMyCinema) {
                    val title = savedTitle ?: uriStr.substringAfterLast("/").substringBefore("?")
                    val duration = appPreferences.getVideoDuration(uriStr)
                    allKnownVideos.add(
                        VideoItem(
                            id = uriStr.hashCode().toLong(),
                            uri = android.net.Uri.parse(uriStr),
                            title = title,
                            duration = duration,
                            size = 0L,
                            bucketId = "mycinema",
                            bucketName = "MYCinema",
                            relativePath = "Movies/MYCinema/",
                            dateAdded = System.currentTimeMillis() / 1000L
                        )
                    )
                }
            }
        }

        val hidden = appPreferences.getHiddenHomeVideos(VideoHomeSection.CONTINUE_WATCHING)
        allKnownVideos.filter { video ->
            val uriStr = video.uri.toString()
            if (uriStr in hidden) return@filter false
            if (appPreferences.isCompleted(uriStr)) return@filter false
            val progress = appPreferences.getVideoProgress(uriStr)
            val duration = if (video.duration > 0L) video.duration else appPreferences.getVideoDuration(uriStr)
            if (progress <= 3000L) return@filter false
            val isStarted = progress >= 5000L || (duration > 0L && (progress.toFloat() / duration) >= 0.01f)
            val isUnfinished = if (duration > 0L) {
                val ratio = progress.toFloat() / duration
                ratio < 0.95f && progress < (duration - 5000L)
            } else {
                progress > 0L
            }
            isStarted && isUnfinished
        }.sortedWith(
            compareByDescending<VideoItem> { appPreferences.getVideoLastPlayedTime(it.uri.toString()) }
                .thenBy { playedOrder[it.uri.toString()] ?: Int.MAX_VALUE }
        ).take(limit)
    }
    return recent to cw
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderListScreen(
    onFolderClick: (String, String) -> Unit,
    onVideoClick: (String) -> Unit,
    onOpenSettings: (String?) -> Unit = {},
    hasVideoPermission: Boolean = true,
    hasAudioPermission: Boolean = true,
    onRequestPermissions: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val c = LocalAppColors.current
    val themeController = LocalThemeController.current
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val repository = remember { VideoRepository(context) }
    val appPreferences = remember { AppPreferences(context) }
    val fileManager = remember { FileManager(context) }
    val coroutineScope = rememberCoroutineScope()
    val libraryFeedback = remember { SnackbarHostState() }
    val adaptive = rememberAdaptiveLayout()

    // Data state (Zero main-thread disk I/O on frame 0; hydrate disk cache on IO if needed)
    val cachedInitialFolders = remember {
        VideoRepository.getMemoryCachedFolders()
            ?.takeIf { it.isNotEmpty() }
            ?: HomeVideoScrollMemory.cachedFoldersSnapshot
    }
    var allFolders by remember { mutableStateOf(cachedInitialFolders) }
    var isLoading by remember { mutableStateOf(cachedInitialFolders.isEmpty() && hasVideoPermission) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var warmedInitialThumbs by remember { mutableStateOf(false) }

    // Navigation state
    val mainTabs = remember { listOf("MYCinema", "Video", "Music") }
    val initialTabIndex = remember {
        val defaultTab = appPreferences.getDefaultStartTab()
        mainTabs.indexOf(defaultTab).coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialTabIndex) { mainTabs.size }
    var currentTab by rememberSaveable { mutableStateOf(appPreferences.getDefaultStartTab()) }
    var showOnlineMusicRedDot by remember { mutableStateOf(!appPreferences.hasSeenOnlineMusicBadge()) }
    var cinemaLibraryOpenType by rememberSaveable { mutableStateOf<String?>(null) }
    var musicPlayerExpanded by rememberSaveable { mutableStateOf(false) }

    // Search & sort state
    var isSearching by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isVideoSearchBarFocused by remember { mutableStateOf(false) }
    var videoRecentSearches by remember { mutableStateOf(appPreferences.getVideoRecentSearches()) }
    val videoFocusManager = LocalFocusManager.current
    LaunchedEffect(searchQuery) {
        val trimmed = searchQuery.trim()
        if (trimmed.length >= 2) {
            kotlinx.coroutines.delay(950L)
            appPreferences.addVideoRecentSearch(trimmed)
            videoRecentSearches = appPreferences.getVideoRecentSearches()
        }
    }
    var sortOrder by remember {
        mutableStateOf(runCatching { SortOrder.valueOf(appPreferences.getSortOrder()) }.getOrDefault(SortOrder.DATE))
    }
    var showSortMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var paletteHudTheme by remember { mutableStateOf<com.example.ymediaplayer.ui.PlayerTheme?>(null) }
    var paletteHudDismissTrigger by remember { mutableLongStateOf(0L) }
    LaunchedEffect(paletteHudDismissTrigger) {
        if (paletteHudDismissTrigger > 0L) {
            kotlinx.coroutines.delay(750L)
            paletteHudTheme = null
        }
    }
    var activeChip by rememberSaveable { mutableStateOf<String?>(null) }
    var isGridView by rememberSaveable { mutableStateOf(false) }
    var currentMediaViewType by remember { mutableStateOf(appPreferences.getMediaViewType()) }
    var favorites by remember { mutableStateOf(appPreferences.getFavorites()) }

    val searchFocusRequester = remember { FocusRequester() }

    // Multi-select state
    var selectedVideoIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val inSelectionMode = selectedVideoIds.isNotEmpty()

    // MYCinema Downloads & Streaming State
    val cinemaDownloads by TorrentEngine.downloads.collectAsState()
    var showCinemaDownloads by remember { mutableStateOf(false) }
    var activeStreamSession by remember { mutableStateOf<CinemaStreamSession?>(null) }
    var cinemaRefreshTrigger by remember { mutableIntStateOf(0) }
    var showCinemaMenu by remember { mutableStateOf(false) }
    var isCinemaDetailOpen by remember { mutableStateOf(false) }
    val cinemaRepository = remember { com.example.ymediaplayer.mycinema.data.MyCinemaRepository() }

    // Context menu / action state
    var videoActionTarget by remember { mutableStateOf<VideoItem?>(null) }
    var videoActionSection by remember { mutableStateOf<VideoHomeSection?>(null) }
    fun openVideoActions(video: VideoItem, section: VideoHomeSection? = null) {
        videoActionSection = section
        videoActionTarget = video
    }
    var folderActionTarget by remember { mutableStateOf<VideoFolder?>(null) }
    var renameVideoTarget by remember { mutableStateOf<VideoItem?>(null) }
    var deleteVideosConfirm by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var videoInfoTarget by remember { mutableStateOf<VideoItem?>(null) }
    var videoInfoData by remember { mutableStateOf<VideoInfo?>(null) }
    var deleteFolderConfirm by remember { mutableStateOf<VideoFolder?>(null) }

    // ─── Rock-Solid Back Navigation ─────────────────────────────────────────
    var lastBackPressTime by remember { mutableLongStateOf(0L) }

    BackHandler(enabled = true) {
        when {
            musicPlayerExpanded -> {
                musicPlayerExpanded = false
            }
            inSelectionMode -> {
                selectedVideoIds = emptySet()
            }
            isSearching -> {
                isSearching = false
                searchQuery = ""
            }
            activeChip != null -> {
                activeChip = null
            }
            videoActionTarget != null -> {
                videoActionTarget = null
            }
            folderActionTarget != null -> {
                folderActionTarget = null
            }
            currentTab != "Video" -> {
                currentTab = "Video"
            }
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressTime < 2000L) {
                    (context as? Activity)?.finish()
                } else {
                    lastBackPressTime = now
                    AppToast.show(context, "Press back again to exit")
                }
            }
        }
    }

    // Delete launcher (Android 11+ requires user confirmation)
    var pendingDeletedUris by remember { mutableStateOf<List<android.net.Uri>>(emptyList()) }
    val hasRecycleBin = FileManager.supportsRecycleBin()
    val handleFileOperation = rememberFileOperationHandler(
        onSuccess = {
            pendingDeletedUris.forEach { appPreferences.clearVideoProgress(it.toString()) }
            pendingDeletedUris = emptyList()
            VideoRepository.invalidateCache()
            selectedVideoIds = emptySet()
            deleteVideosConfirm = emptyList()
            renameVideoTarget = null
            deleteFolderConfirm = null
            refreshTrigger++
        },
        onFailure = { pendingDeletedUris = emptyList(); AppToast.showLong(context, it) },
        onCancelled = { pendingDeletedUris = emptyList() }
    )
    val requestVideoDeletion: (List<VideoItem>) -> Unit = { videos ->
        if (appPreferences.isConfirmDeleteEnabled()) {
            deleteVideosConfirm = videos
        } else {
            val uris = videos.map { it.uri }
            pendingDeletedUris = uris
            coroutineScope.launch { handleFileOperation(fileManager.deleteVideos(uris)) }
        }
    }

    // Live auto-refresh: watch MediaStore + Download/Movies directories for instant download & file changes
    DisposableEffect(Unit) {
        var lastObserverRefreshMs = 0L
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        val triggerDebouncedRefresh = {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastObserverRefreshMs >= 350L) {
                lastObserverRefreshMs = now
                VideoRepository.invalidateCache()
                refreshTrigger++
            }
        }
        val observer = object : android.database.ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                triggerDebouncedRefresh()
            }
        }
        context.contentResolver.registerContentObserver(
            android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )
        runCatching {
            context.contentResolver.registerContentObserver(
                android.provider.MediaStore.Files.getContentUri("external"),
                true,
                observer
            )
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            runCatching {
                context.contentResolver.registerContentObserver(
                    android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    true,
                    observer
                )
            }
        }
        val downloadWatcher = com.example.ymediaplayer.data.DownloadDirectoryWatcher {
            VideoRepository.invalidateCache()
            refreshTrigger++
        }.apply { start() }
        onDispose {
            context.contentResolver.unregisterContentObserver(observer)
            downloadWatcher.stop()
        }
    }

    // Refresh automatically on resume when MediaStore, cache, or Download directories changed
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var pausedOnce = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                pausedOnce = true
            } else if (event == Lifecycle.Event.ON_RESUME && pausedOnce) {
                if (VideoRepository.getMemoryCachedFolders() == null ||
                    VideoRepository.hasMediaStoreChanged(context) ||
                    com.example.ymediaplayer.data.ActiveDownloadScanner.hasDownloadDirsChanged()
                ) {
                    VideoRepository.invalidateCache()
                    refreshTrigger++
                }
                favorites = appPreferences.getFavorites()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(isLoading, allFolders, currentTab, hasVideoPermission) {
        val readyForStartTab = when (currentTab) {
            "Video" -> !isLoading || allFolders.isNotEmpty() || !hasVideoPermission
            else -> true
        }
        if (readyForStartTab) {
            androidx.compose.runtime.withFrameNanos { }
            AppLaunchCoordinator.markHomeContentReady()
        }
    }

    // Load data off main thread
    LaunchedEffect(refreshTrigger, hasVideoPermission) {
        if (allFolders.isEmpty()) {
            val diskCached = repository.getCachedFolders()
            if (!diskCached.isNullOrEmpty()) {
                allFolders = diskCached
                isLoading = false
            } else {
                isLoading = true
            }
        }
        val latest = repository.getFoldersWithVideos()
        if (allFolders.isEmpty() || latest != allFolders) {
            allFolders = latest
        }
        isLoading = false

        // Warm up only the first visible thumbnails once without rebuilding full URI lists
        if (!warmedInitialThumbs && latest.isNotEmpty()) {
            warmedInitialThumbs = true
            val warmUpUris = withContext(Dispatchers.Default) {
                latest.asSequence().flatMap { it.videos.asSequence() }.map { it.uri }.take(18).toList()
            }
            com.example.ymediaplayer.util.MediaStoreVideoFetcher.warmUpThumbnails(context, warmUpUris, limit = 18)
        }

        // Background preload music library after initial video frames settle
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                if (currentTab != "Music") kotlinx.coroutines.delay(750L)
                if (hasAudioPermission && com.example.ymediaplayer.data.MusicRepository.getCachedMusic() == null) {
                    val mRepo = com.example.ymediaplayer.data.MusicRepository(context)
                    val songs = mRepo.getMusicFiles()
                    if (com.example.ymediaplayer.service.MusicService.currentPlaylist.isEmpty()) {
                        com.example.ymediaplayer.service.MusicService.currentPlaylist = songs
                    }
                }
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(isSearching) {
        if (isSearching) searchFocusRequester.requestFocus()
    }

    LaunchedEffect(com.example.ymediaplayer.MainActivity.openMusicTrigger.value) {
        if (com.example.ymediaplayer.MainActivity.openMusicTrigger.value) {
            currentTab = "Music"
        }
    }

    val toggleFavorite: (String) -> Unit = { uri ->
        val becomingFavorite = !favorites.contains(uri)
        appPreferences.toggleFavorite(uri)
        favorites = appPreferences.getFavorites()
        if (becomingFavorite) {
            AppHeartFeedback.trigger()
        }
    }
    val removeFromHomeSection: (VideoItem, VideoHomeSection) -> Unit = { video, section ->
        val uri = video.uri.toString()
        appPreferences.hideHomeVideo(section, uri)
        coroutineScope.launch {
            if (libraryFeedback.showImmediate("Removed from ${section.title}", "Undo", duration = SnackbarDuration.Short)
                == SnackbarResult.ActionPerformed) appPreferences.restoreHomeVideo(section, uri)
        }
    }

    // Synchronously initialize displayFolders, allUniqueVideos, and home shelves from cached folders
    // so Frame 0 already contains Recently Added & Continue Watching above Folders (never jumping down).
    val initialUniqueVideos = remember {
        if (cachedInitialFolders.isNotEmpty()) {
            cachedInitialFolders.flatMap { it.videos }.distinctBy { it.uri.toString() }
        } else emptyList()
    }
    val initialShelves = remember {
        if (cachedInitialFolders.isNotEmpty()) {
            computeHomeVideoShelves(initialUniqueVideos, appPreferences)
        } else emptyList<VideoItem>() to emptyList()
    }
    val progressVersion = appPreferences.lastProgressUpdate.longValue
    val pinnedFolderIds = remember(progressVersion) {
        appPreferences.getPinnedFolders()
    }
    val displayFolders = remember(allFolders, searchQuery, sortOrder, activeChip, favorites, pinnedFolderIds) {
        if (allFolders.isEmpty()) {
            emptyList()
        } else {
            computeDisplayVideoFolders(
                allFolders = allFolders,
                searchQuery = searchQuery,
                sortOrder = sortOrder,
                activeChip = activeChip,
                favorites = favorites,
                pinnedIds = pinnedFolderIds
            )
        }
    }
    var allUniqueVideos by remember { mutableStateOf(initialUniqueVideos) }

    val searchMatchingFolders = remember(allFolders, searchQuery, sortOrder) {
        if (searchQuery.isBlank()) emptyList()
        else allFolders.filter {
            it.name.contains(searchQuery.trim(), ignoreCase = true)
        }.sortFoldersWithOrder(sortOrder)
    }

    var recentlyAddedVideos by remember { mutableStateOf(initialShelves.first) }
    var continueWatchingVideos by remember { mutableStateOf(initialShelves.second) }
    var lastComputedShelfSig by remember {
        mutableStateOf<List<Any?>?>(
            if (cachedInitialFolders.isNotEmpty()) {
                listOf(cachedInitialFolders, progressVersion, refreshTrigger)
            } else null
        )
    }

    LaunchedEffect(allFolders, progressVersion, refreshTrigger) {
        val sig = listOf(allFolders, progressVersion, refreshTrigger)
        if (sig == lastComputedShelfSig) return@LaunchedEffect
        withContext(Dispatchers.Default) {
            val unique = allFolders.flatMap { it.videos }.distinctBy { it.uri.toString() }
            val (recent, cw) = computeHomeVideoShelves(unique, appPreferences)
            withContext(Dispatchers.Main) {
                allUniqueVideos = unique
                recentlyAddedVideos = recent
                continueWatchingVideos = cw
                if (allFolders.isNotEmpty()) {
                    HomeVideoScrollMemory.cachedFoldersSnapshot = allFolders
                }
                lastComputedShelfSig = sig
            }
        }
    }

    val searchMatchingVideos = remember(allUniqueVideos, searchQuery, sortOrder) {
        if (searchQuery.isBlank()) emptyList()
        else allUniqueVideos.filter {
            it.title.contains(searchQuery.trim(), ignoreCase = true)
        }.sortVideosWithOrder(sortOrder)
    }

    val totalVideoCount = remember(allUniqueVideos) { allUniqueVideos.size }
    val totalSize = remember(allUniqueVideos) { allUniqueVideos.sumOf { it.size } }

    val movieVideos = remember(allUniqueVideos, cinemaDownloads) {
        val inProgressPaths = cinemaDownloads.values.filter {
            it.status != TorrentDownloadState.Status.FINISHED
        }.mapNotNull { it.savePath }.toSet()
        val inProgressTitles = cinemaDownloads.values.filter {
            it.status != TorrentDownloadState.Status.FINISHED
        }.map { it.title.lowercase().trim() }.toSet()

        allUniqueVideos.filter { video ->
            val vUri = video.uri.toString()
            val vTitle = video.title.lowercase()
            val isDownloading = inProgressPaths.any { path -> vUri.contains(path) } ||
                inProgressTitles.any { title -> vTitle.contains(title) || title.contains(vTitle) }

            !isDownloading && (video.duration >= 3600_000L || video.bucketName.equals("MYCinema", ignoreCase = true))
        }
    }
    val totalMovieCount = movieVideos.size
    val totalMovieSize = remember(movieVideos) { movieVideos.sumOf { it.size } }
    val favoritesCount = remember(favorites, allUniqueVideos) {
        val allUris = allUniqueVideos.map { it.uri.toString() }.toSet()
        favorites.count { allUris.contains(it) }
    }
    val downloaderCount = remember(allFolders) {
        allFolders.filter { it.name.contains("Download", ignoreCase = true) }.sumOf { it.videos.size }
    }

    var homeFooterHeightPx by remember { mutableIntStateOf(0) }
    val homeBottomPadding = with(LocalDensity.current) { homeFooterHeightPx.toDp() } + 8.dp
    val videoListState = rememberLazyListState()
    val videoSearchListState = rememberLazyListState()
    val videoFlatListState = rememberLazyListState()
    var hasUserScrolledVideoFeed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(videoListState.isScrollInProgress) {
        if (videoListState.isScrollInProgress) {
            hasUserScrolledVideoFeed = true
        }
    }
    val showingVideoSearch = searchQuery.isNotBlank() || isSearching
    val showingFlatVideoChip = activeChip == "All Videos" || activeChip == "Favorites"
    val activeVideoListState = when {
        showingVideoSearch -> videoSearchListState
        showingFlatVideoChip -> videoFlatListState
        else -> videoListState
    }
    val openVideoFolder: (String, String) -> Unit = { folderId, folderName ->
        if (!showingVideoSearch && !showingFlatVideoChip) {
            hasUserScrolledVideoFeed = true
            HomeVideoScrollMemory.saveForNavigation(videoListState, allFolders)
        }
        onFolderClick(folderId, folderName)
    }
    LaunchedEffect(
        displayFolders,
        recentlyAddedVideos,
        continueWatchingVideos,
        isGridView,
        adaptive.folderGridColumns,
        adaptive.folderListColumns,
        showingVideoSearch,
        showingFlatVideoChip
    ) {
        if (HomeVideoScrollMemory.pendingRestoreOnReturn &&
            !showingVideoSearch && !showingFlatVideoChip && displayFolders.isNotEmpty()
        ) {
            val currentKeys = resolveVideoListItemKeys(
                displayFolders = displayFolders,
                hasRecentlyAdded = recentlyAddedVideos.isNotEmpty(),
                hasContinueWatching = continueWatchingVideos.isNotEmpty(),
                isGridView = isGridView,
                gridColumns = adaptive.folderGridColumns,
                listColumns = adaptive.folderListColumns
            )
            val (targetIdx, targetOffset) = resolveRestoredScrollTarget(
                savedKey = HomeVideoScrollMemory.savedAnchorKey,
                savedIndex = HomeVideoScrollMemory.savedIndex,
                savedOffset = HomeVideoScrollMemory.savedOffset,
                currentKeys = currentKeys
            )
            HomeVideoScrollMemory.clearPendingRestore()
            hasUserScrolledVideoFeed = targetIdx > 0 || targetOffset > 0
            videoListState.scrollToItem(targetIdx, targetOffset)
        } else if (!hasUserScrolledVideoFeed &&
            !showingVideoSearch && !showingFlatVideoChip &&
            (videoListState.firstVisibleItemIndex > 0 || videoListState.firstVisibleItemScrollOffset > 0)
        ) {
            // Ensure cold-start / async shelf insertion never leaves the viewport shifted down onto Folders
            videoListState.scrollToItem(0, 0)
        }
    }
    val homeBackdropLayer = rememberGraphicsLayer()
    var homeBackdropPosition by remember { mutableStateOf(Offset.Zero) }
    val homePremiumBackdrop = remember { PremiumBackdrop(homeBackdropLayer) }
    var programmaticNavToken by remember { mutableLongStateOf(0L) }
    var activeProgrammaticNavToken by remember { mutableLongStateOf(0L) }
    var isPillSliding by remember { mutableStateOf(false) }
    var pillDragProgress by remember { mutableFloatStateOf(initialTabIndex.toFloat()) }
    var rememberedTopBarPadding by remember { mutableStateOf(0.dp) }
    var fullPlayerOverlay by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    val homeMusicParallaxFraction by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (musicPlayerExpanded) -0.22f else 0f,
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = 300,
            easing = androidx.compose.animation.core.FastOutSlowInEasing
        ),
        label = "homeMusicParallax"
    )

    // ─── Main Layout ────────────────────────────────────────────────────────
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.baseBackground)
            .onGloballyPositioned {
                homeBackdropPosition = it.positionInRoot()
                homePremiumBackdrop.position = it.positionOnScreen()
            }
    ) {
        CompositionLocalProvider(LocalPremiumBackdrop provides homePremiumBackdrop) {
        val captureHomeBackdrop = !isCinemaDetailOpen && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val fraction = homeMusicParallaxFraction
                    if (kotlin.math.abs(fraction) > 0.0005f) {
                        translationX = size.width * fraction
                    }
                }
        ) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (captureHomeBackdrop) Modifier.homeBackdropSource(homeBackdropLayer) else Modifier)
        ) {
        CanvasBg()
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(libraryFeedback,
                    modifier = Modifier.padding(bottom = if (!isCinemaDetailOpen) homeBottomPadding else 0.dp)
                ) { data ->
                    Snackbar(data, containerColor = c.cardBgElevated, contentColor = c.textPrimary,
                        actionColor = c.accentBlue)
                }
            },
            topBar = {
                if (!isCinemaDetailOpen) {
                    if (inSelectionMode) {
                        MultiSelectTopBar(
                            selectedCount = selectedVideoIds.size,
                            onClearSelection = { selectedVideoIds = emptySet() },
                            onDeleteSelected = {
                                val items = displayFolders.flatMap { it.videos }.filter { selectedVideoIds.contains(it.id) }
                                requestVideoDeletion(items)
                            },
                            onShareSelected = {
                                val uris = displayFolders.flatMap { it.videos }.filter { selectedVideoIds.contains(it.id) }.map { it.uri }
                                val intent = fileManager.buildShareMultipleIntent(uris)
                                try {
                                    context.startActivity(android.content.Intent.createChooser(intent, "Share videos"))
                                } catch (_: Exception) {
                                    AppToast.show(context, "No app found to share")
                                }
                                selectedVideoIds = emptySet()
                            },
                            onSelectAll = {
                                selectedVideoIds = displayFolders.flatMap { it.videos }.map { it.id }.toSet()
                            }
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth()
                                    .premiumGlass(useBackdrop = false),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = adaptive.contentMaxWidth)
                                    .statusBarsPadding()
                                    .padding(horizontal = adaptive.horizontalGutter, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                if (isSearching) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp)
                                            .then(
                                                if (c.isMatte) Modifier
                                                else Modifier.shadow(
                                                    elevation = 8.dp,
                                                    shape = RoundedCornerShape(23.dp),
                                                    ambientColor = if (c.isDark) Color.Black.copy(alpha = 0.55f) else c.cardShadowColor,
                                                    spotColor = if (c.isDark) Color.Black.copy(alpha = 0.45f) else c.cardShadowColor
                                                )
                                            )
                                            .clip(RoundedCornerShape(23.dp))
                                            .background(
                                                if (c.isMatte) SolidColor(c.cardBgElevated)
                                                else Brush.verticalGradient(
                                                    listOf(
                                                        if (c.isDark) c.cardBgElevated else Color.White,
                                                        c.cardBg
                                                    )
                                                )
                                            )
                                            .border(
                                                1.3.dp,
                                                if (c.isMatte) SolidColor(c.glassBorder)
                                                else if (searchQuery.isNotBlank()) Brush.verticalGradient(listOf(c.accentBlue, c.cardBorderHighlight, c.accentBlue.copy(alpha = 0.4f)))
                                                else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow)),
                                                RoundedCornerShape(23.dp)
                                            )
                                            .padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = c.accentBlue,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                            if (searchQuery.isEmpty()) {
                                                Text("Search any folder or video...", color = c.textHint, fontSize = 14.sp)
                                            }
                                            BasicTextField(
                                                value = searchQuery,
                                                onValueChange = { searchQuery = it },
                                                singleLine = true,
                                                textStyle = TextStyle(color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                                                cursorBrush = SolidColor(c.accentBlue),
                                                modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester)
                                            )
                                        }
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(48.dp)) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = c.textSecondary, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    TextButton(
                                        onClick = { isSearching = false; searchQuery = "" },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text("Cancel", color = c.accentBlue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                } else {
                                    val currentVersionName = remember(context) { UpdateManager.getCurrentVersionName(context) }
                                    val detectedUpdate = UpdateManager.availableUpdate.value
                                    val pendingUpdateVersion = detectedUpdate
                                        ?.takeIf { UpdateManager.isNewer(it.versionName, currentVersionName) }
                                        ?.versionName
                                    LibraryHeader(
                                        title = currentTab,
                                        summary = when {
                                            currentTab == "Video" && totalVideoCount > 0 ->
                                                "$totalVideoCount videos · ${formatSize(totalSize)}"
                                            currentTab == "Music" && MusicService.totalTracksCount.intValue > 0 ->
                                                "${MusicService.totalTracksCount.intValue} tracks · ${formatSize(MusicService.totalTracksSize.longValue)}"
                                            currentTab == "MYCinema" -> {
                                                val activeCount = cinemaDownloads.values.count {
                                                    it.status == TorrentDownloadState.Status.DOWNLOADING ||
                                                    it.status == TorrentDownloadState.Status.CONNECTING ||
                                                    it.status == TorrentDownloadState.Status.STREAMING
                                                }
                                                when {
                                                    activeCount > 0 && totalMovieCount > 0 ->
                                                        "$totalMovieCount movies · ${formatSize(totalMovieSize)} · $activeCount downloading"
                                                    activeCount > 0 ->
                                                        "$activeCount downloading"
                                                    totalMovieCount > 0 ->
                                                        "$totalMovieCount movies · ${formatSize(totalMovieSize)}"
                                                    else -> "0 movies · Explore Movies & Shows"
                                                }
                                            }
                                            else -> null
                                        },
                                        actionCount = (if (currentTab == "MYCinema") 4 else 3) + if (pendingUpdateVersion != null) 1 else 0,
                                        updateVersion = pendingUpdateVersion,
                                        onUpdateClick = {
                                            view.performHaptic(HapticType.LIGHT)
                                            UpdateManager.openUpdateDialog()
                                        },
                                        onUpdateLongClick = {
                                            view.performHaptic(HapticType.MEDIUM)
                                            onOpenSettings("update_history")
                                        }
                                    ) {
                                        // 1. Color Theme Palette button
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .combinedClickable(
                                                    onClick = {
                                                        view.performHaptic(HapticType.LIGHT)
                                                        val next = themeController.cycleColorTheme()
                                                        paletteHudTheme = next
                                                        paletteHudDismissTrigger = System.currentTimeMillis()
                                                    },
                                                    onLongClick = {
                                                        view.performHaptic(HapticType.LIGHT)
                                                        showThemeDialog = true
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Palette, contentDescription = "Theme", tint = c.accentBlue, modifier = Modifier.size(22.dp))
                                        }

                                        // 2. Light / Dark Mode button
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .holdActionHint { "Switch Light/Dark theme · Current: ${themeController.mode.displayName}" }
                                                .clickable {
                                                    view.performHaptic(HapticType.LIGHT)
                                                    themeController.cycleThemeMode()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (c.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                                contentDescription = "Theme: ${themeController.mode.displayName}",
                                                tint = c.textPrimary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }

                                        // 3. Downloads badge (for MYCinema)
                                        if (currentTab == "MYCinema") {
                                            val activeCount = cinemaDownloads.values.count {
                                                it.status == TorrentDownloadState.Status.DOWNLOADING ||
                                                it.status == TorrentDownloadState.Status.CONNECTING ||
                                                it.status == TorrentDownloadState.Status.STREAMING
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .holdActionHint {
                                                        if (activeCount > 0) "Open MYCinema Downloads · $activeCount active"
                                                        else "Open MYCinema Downloads"
                                                    }
                                                    .clickable {
                                                        view.performHaptic(HapticType.LIGHT)
                                                        showCinemaDownloads = true
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                BadgedBox(
                                                    badge = {
                                                        if (activeCount > 0) {
                                                            Badge(containerColor = Color(0xFF00E676)) {
                                                                Text("$activeCount", color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                                            }
                                                        }
                                                    }
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Download,
                                                        contentDescription = "Downloads",
                                                        tint = if (activeCount > 0) Color(0xFF00E676) else c.textPrimary,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }
                                        }

                                        // 4. Settings / More button (Three dots on MYCinema)
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .holdActionHint {
                                                    if (currentTab == "MYCinema") "Open MYCinema Menu (Favorites & Watch History)"
                                                    else "Open App Settings"
                                                }
                                                .clickable {
                                                    view.performHaptic(HapticType.LIGHT)
                                                    if (currentTab == "MYCinema") {
                                                        showCinemaMenu = true
                                                    } else {
                                                        onOpenSettings(if (currentTab == "Music") "Music" else null)
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                if (currentTab == "MYCinema") Icons.Rounded.MoreVert else Icons.Rounded.Settings,
                                                contentDescription = "Settings",
                                                tint = c.textPrimary,
                                                modifier = Modifier.size(22.dp)
                                            )

                                            if (currentTab == "MYCinema") {
                                                DropdownMenu(
                                                    expanded = showCinemaMenu,
                                                    onDismissRequest = { showCinemaMenu = false },
                                                    containerColor = c.dropdownBg
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text("My Favorites", color = c.textPrimary, fontSize = 13.5.sp) },
                                                        leadingIcon = { Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Color(0xFFE50914), modifier = Modifier.size(20.dp)) },
                                                        onClick = {
                                                            showCinemaMenu = false
                                                            cinemaLibraryOpenType = "favorites"
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("My Watchlist", color = c.textPrimary, fontSize = 13.5.sp) },
                                                        leadingIcon = { Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = Color(0xFFFFB300), modifier = Modifier.size(20.dp)) },
                                                        onClick = {
                                                            showCinemaMenu = false
                                                            cinemaLibraryOpenType = "watchlist"
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Watch History", color = c.textPrimary, fontSize = 13.5.sp) },
                                                        leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null, tint = Color(0xFF29B6F6), modifier = Modifier.size(20.dp)) },
                                                        onClick = {
                                                            showCinemaMenu = false
                                                            cinemaLibraryOpenType = "history"
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Refresh Feeds", color = c.textPrimary, fontSize = 13.5.sp) },
                                                        leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(20.dp)) },
                                                        onClick = {
                                                            showCinemaMenu = false
                                                            cinemaRefreshTrigger++
                                                            AppToast.show(context, "Refreshing feeds...")
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Downloads Manager", color = c.textPrimary, fontSize = 13.5.sp) },
                                                        leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(20.dp)) },
                                                        onClick = {
                                                            showCinemaMenu = false
                                                            showCinemaDownloads = true
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Clear Cinema Cache", color = c.textPrimary, fontSize = 13.5.sp) },
                                                        leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = Color(0xFFFF9800), modifier = Modifier.size(20.dp)) },
                                                        onClick = {
                                                            showCinemaMenu = false
                                                            cinemaRepository.clearCache()
                                                            cinemaRefreshTrigger++
                                                            AppToast.show(context, "Cinema cache cleared")
                                                        }
                                                    )
                                                    HorizontalDivider(color = c.glassBorder)
                                                    DropdownMenuItem(
                                                        text = { Text("App Settings", color = c.textPrimary, fontSize = 13.5.sp) },
                                                        leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp)) },
                                                        onClick = {
                                                            showCinemaMenu = false
                                                            onOpenSettings(null)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        } // end frosted glass Box
                    }
                }
            },
            modifier = modifier
        ) { paddingValues ->
            val currentTopPadding = paddingValues.calculateTopPadding()
            if (currentTopPadding > 0.dp && currentTopPadding != rememberedTopBarPadding) {
                rememberedTopBarPadding = currentTopPadding
            }
            // Scrub pager smoothly 1:1 while the user drags across the bottom switcher pill.
            LaunchedEffect(isPillSliding) {
                if (!isPillSliding) return@LaunchedEffect
                androidx.compose.runtime.snapshotFlow { pillDragProgress }
                    .collect { progress ->
                        val basePage = kotlin.math.round(progress).toInt().coerceIn(0, mainTabs.lastIndex)
                        val offsetFraction = (progress - basePage).coerceIn(-0.5f, 0.5f)
                        pagerState.scrollToPage(basePage, offsetFraction)
                    }
            }

            // Publish manual swipe settle only when no programmatic pill/back navigation or pill drag is driving the pager.
            LaunchedEffect(pagerState.currentPage, pagerState.settledPage, pagerState.isScrollInProgress, activeProgrammaticNavToken, isPillSliding) {
                if (activeProgrammaticNavToken != 0L || isPillSliding || pagerState.isScrollInProgress) return@LaunchedEffect
                val settledIdx = pagerState.currentPage.coerceIn(0, mainTabs.lastIndex)
                val pageTab = mainTabs.getOrNull(settledIdx) ?: return@LaunchedEffect
                if (currentTab != pageTab) {
                    currentTab = pageTab
                    if (pageTab != "Video") selectedVideoIds = emptySet()
                }
            }

            // Drive pager smoothly whenever currentTab changes (pill tap, deep link, back press).
            // Monotonic tokens prevent cancelled intermediate animations from prematurely clearing the lock.
            LaunchedEffect(currentTab, isPillSliding) {
                if (isPillSliding) return@LaunchedEffect
                val targetPage = mainTabs.indexOf(currentTab)
                if (targetPage in mainTabs.indices) {
                    val alreadyAtTarget = pagerState.currentPage == targetPage &&
                        kotlin.math.abs(pagerState.currentPageOffsetFraction) < 0.005f
                    if (!alreadyAtTarget) {
                        val token = ++programmaticNavToken
                        activeProgrammaticNavToken = token
                        try {
                            val pageDistance = kotlin.math.abs(pagerState.currentPage - targetPage)
                            pagerState.animateScrollToPage(
                                page = targetPage,
                                animationSpec = androidx.compose.animation.core.tween(
                                    durationMillis = if (pageDistance > 1) 290 else 230,
                                    easing = androidx.compose.animation.core.FastOutSlowInEasing
                                )
                            )
                        } finally {
                            if (activeProgrammaticNavToken == token) {
                                activeProgrammaticNavToken = 0L
                            }
                        }
                    }
                }
            }

            LaunchedEffect(MainActivity.openCinemaDeepLink.value) {
                if (MainActivity.openCinemaDeepLink.value != null) {
                    currentTab = "MYCinema"
                }
            }

            val canSwipePages = !isCinemaDetailOpen && !musicPlayerExpanded && selectedVideoIds.isEmpty() && searchQuery.isEmpty()

            val fastFlingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                snapPositionalThreshold = 0.26f
            )

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .smoothFrameRate(LocalObservedRefreshRate.current),
                userScrollEnabled = canSwipePages,
                beyondViewportPageCount = 1,
                key = { page -> mainTabs[page] },
                flingBehavior = fastFlingBehavior
            ) { page ->
                when (mainTabs[page]) {
                    "MYCinema" -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .homeTabPageEffect(pagerState = pagerState, page = page, tab = "MYCinema")
                                .padding(top = if (isCinemaDetailOpen) 0.dp else paddingValues.calculateTopPadding())
                        ) {
                            MyCinemaScreen(
                                repository = cinemaRepository,
                                refreshTrigger = cinemaRefreshTrigger,
                                onDetailStateChanged = { isCinemaDetailOpen = it },
                                onPlayOfflineMovie = { movie, allOffline ->
                                    if (com.example.ymediaplayer.mycinema.service.TorrentEngine.isSparseUncompletedFile(movie.file)) {
                                        AppToast.showLong(
                                            context,
                                            "\"${movie.title}\" download is incomplete and cannot be played offline yet."
                                        )
                                        return@MyCinemaScreen
                                    }
                                    val playlist = allOffline.map { m ->
                                        VideoItem(
                                            id = m.file.absolutePath.hashCode().toLong(),
                                            uri = android.net.Uri.fromFile(m.file),
                                            title = m.title,
                                            duration = m.durationMs,
                                            size = m.file.length(),
                                            bucketId = "mycinema",
                                            bucketName = "MYCinema",
                                            relativePath = "Movies/MYCinema/",
                                            dateAdded = m.file.lastModified() / 1000L
                                        )
                                    }
                                    com.example.ymediaplayer.player.VideoPlaybackManager.activePlaylistQueue = playlist
                                    val dims = com.example.ymediaplayer.data.VideoRepository.getCachedVideoDimensions(movie.file.absolutePath)
                                    if (dims != null) {
                                        com.example.ymediaplayer.player.VideoPlaybackManager.setInitialDimensions(dims.first, dims.second)
                                    }
                                    com.example.ymediaplayer.service.MusicService.pauseMusic()
                                    com.example.ymediaplayer.ui.VideoPlayerActivity.finishPipIfActive()
                                    com.example.ymediaplayer.player.VideoPlaybackManager.releasePlayer()
                                    val movieIntent = Intent(context, com.example.ymediaplayer.ui.VideoPlayerActivity::class.java).apply {
                                        flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                        putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_VIDEO_URL, movie.file.absolutePath)
                                        putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_VIDEO_TITLE, movie.title)
                                        if (!movie.posterUrl.isNullOrBlank()) {
                                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_POSTER_URL, movie.posterUrl)
                                        }
                                    }
                                    try {
                                        context.startActivity(movieIntent)
                                    } catch (_: Exception) {
                                        AppToast.show(context, "Could not open player")
                                    }
                                },
                                onStreamSource = { item, source, requestedAudioLanguage ->
                                    val displayTitle = item.displayNameWithEpisode
                                    val cleanTitle = item.baseDisplayName
                                    val hash = TorrentEngine.startStream(context, source, displayTitle)
                                    if (hash != null) {
                                        if (!item.fullPosterUrl.isNullOrBlank()) {
                                            appPreferences.saveCinemaPoster(cleanTitle, item.fullPosterUrl)
                                            appPreferences.saveCinemaPoster(displayTitle, item.fullPosterUrl)
                                            appPreferences.saveCinemaPoster(hash, item.fullPosterUrl)
                                        }
                                        appPreferences.saveCinemaWatchHistory(
                                            item.copy(
                                                title = if (!item.isSeries) cleanTitle else item.title,
                                                name = if (item.isSeries) cleanTitle else item.name
                                            )
                                        )
                                        com.example.ymediaplayer.service.MusicService.pauseMusic()
                                        com.example.ymediaplayer.ui.VideoPlayerActivity.finishPipIfActive()
                                        com.example.ymediaplayer.player.VideoPlaybackManager.releasePlayer()
                                        val streamIntent = Intent(context, com.example.ymediaplayer.ui.VideoPlayerActivity::class.java).apply {
                                            flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_VIDEO_URL, TorrentEngine.getFilePath(context, hash) ?: "")
                                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_VIDEO_TITLE, displayTitle)
                                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_POSTER_URL, item.fullPosterUrl ?: "")
                                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_BACKDROP_URL, item.fullBackdropUrl ?: "")
                                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_LOGO_URL, item.fullLogoUrl ?: "")
                                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_TORRENT_HASH, hash)
                                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_IS_STREAMING, true)
                                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_CINEMA_SHOW_ID, item.id)
                                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_CINEMA_SEASON, item.selectedSeason ?: 0)
                                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_CINEMA_EPISODE, item.selectedEpisode ?: 0)
                                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_CINEMA_IS_SERIES, item.isSeries)
                                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_PREFERRED_AUDIO_LANGUAGE, requestedAudioLanguage ?: "")
                                        }
                                        try {
                                            context.startActivity(streamIntent)
                                        } catch (_: Exception) {
                                            AppToast.show(context, "Could not open player")
                                        }
                                    } else {
                                        AppToast.show(context, "Failed to start streaming")
                                    }
                                },
                                onDownloadSource = { item, source ->
                                    val displayTitle = item.displayNameWithEpisode
                                    val cleanTitle = item.baseDisplayName
                                    val hash = TorrentEngine.startDownload(context, source, displayTitle, isSequential = false)
                                    if (hash != null) {
                                        if (!item.fullPosterUrl.isNullOrBlank()) {
                                            appPreferences.saveCinemaPoster(cleanTitle, item.fullPosterUrl)
                                            appPreferences.saveCinemaPoster(displayTitle, item.fullPosterUrl)
                                            appPreferences.saveCinemaPoster(hash, item.fullPosterUrl)
                                        }
                                        TorrentDownloadService.start(context, hash, displayTitle)
                                        AppToast.show(context, "Download started: $displayTitle")
                                    } else {
                                        AppToast.show(context, "Failed to start download")
                                    }
                                },
                                libraryOpenType = cinemaLibraryOpenType,
                                onCloseLibrary = { cinemaLibraryOpenType = null }
                            )
                        }
                    }
                    "Video" -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .homeTabPageEffect(pagerState = pagerState, page = page, tab = "Video")
                        ) {
                    if (isLoading && allFolders.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.accentBlue, strokeWidth = 3.dp)
                }
            } else if (allFolders.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(32.dp).clip(RoundedCornerShape(28.dp))
                            .background(c.glassBg).border(0.5.dp, c.glassBorder, RoundedCornerShape(28.dp))
                            .padding(horizontal = 40.dp, vertical = 32.dp)
                    ) {
                        Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(64.dp))
                        Spacer(Modifier.height(16.dp))
                        Text(if (hasVideoPermission) "No Videos Found" else "Video Access Needed", color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (hasVideoPermission) "Videos on your device will show up here" else "Allow video access to browse and play your videos",
                            color = c.textSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(20.dp))
                        Button(onClick = { if (hasVideoPermission) refreshTrigger++ else onRequestPermissions() }, colors = ButtonDefaults.buttonColors(containerColor = c.accentBlue, contentColor = Color.White)) {
                            Text(if (hasVideoPermission) "Rescan" else "Allow Access")
                        }
                    }
                }

            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = paddingValues.calculateTopPadding()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Expanded Search Bar
                    Box(
                        modifier = Modifier
                            .widthIn(max = adaptive.contentMaxWidth)
                            .fillMaxWidth()
                            .padding(horizontal = adaptive.horizontalGutter, vertical = 6.dp)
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
                                            appPreferences.addVideoRecentSearch(trimmed)
                                            videoRecentSearches = appPreferences.getVideoRecentSearches()
                                        }
                                        videoFocusManager.clearFocus()
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { isVideoSearchBarFocused = it.isFocused },
                                decorationBox = { innerTextField ->
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "Search videos, folders...",
                                            color = c.textSecondary.copy(alpha = 0.7f),
                                            fontSize = 14.sp
                                        )
                                    }
                                    innerTextField()
                                }
                            )
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(28.dp)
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
                        visible = isVideoSearchBarFocused && searchQuery.isBlank() && videoRecentSearches.isNotEmpty()
                    ) {
                        RecentSearchHistoryRow(
                            recentSearches = videoRecentSearches,
                            onPickQuery = { term ->
                                searchQuery = term
                                appPreferences.addVideoRecentSearch(term)
                                videoRecentSearches = appPreferences.getVideoRecentSearches()
                            },
                            onDeleteQuery = { term ->
                                appPreferences.removeVideoRecentSearch(term)
                                videoRecentSearches = appPreferences.getVideoRecentSearches()
                            },
                            modifier = Modifier.widthIn(max = adaptive.contentMaxWidth)
                        )
                    }

                    val flatVideos = remember(displayFolders) {
                        displayFolders.filter { it.id != "recently_added" }.flatMap { it.videos }.distinctBy { it.id }
                    }
                    val chunkedFlatGrid2 = remember(flatVideos, adaptive.videoGrid2Columns) {
                        flatVideos.chunked(adaptive.videoGrid2Columns)
                    }
                    val chunkedFlatGrid3 = remember(flatVideos, adaptive.videoGrid3Columns) {
                        flatVideos.chunked(adaptive.videoGrid3Columns)
                    }
                    val chunkedGridFolders = remember(displayFolders, adaptive.folderGridColumns) {
                        displayFolders.chunked(adaptive.folderGridColumns)
                    }
                    val chunkedListFolders = remember(displayFolders, adaptive.folderListColumns) {
                        displayFolders.chunked(adaptive.folderListColumns)
                    }

                    LazyColumn(
                        state = activeVideoListState,
                        modifier = Modifier
                            .widthIn(max = adaptive.contentMaxWidth)
                            .fillMaxSize()
                            .smoothFrameRate(LocalObservedRefreshRate.current),
                        contentPadding = PaddingValues(bottom = homeBottomPadding)
                    ) {
                        if (searchQuery.isNotBlank() || isSearching) {
                        if (searchQuery.isBlank()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 48.dp, start = 24.dp, end = 24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(22.dp))
                                            .background(c.glassBg)
                                            .border(1.dp, c.glassBorder, RoundedCornerShape(22.dp))
                                            .padding(horizontal = 24.dp, vertical = 28.dp)
                                    ) {
                                        Icon(Icons.Rounded.Search, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(44.dp))
                                        Spacer(Modifier.height(12.dp))
                                        Text("Search Folders or Videos", color = c.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(6.dp))
                                        Text("Type a name above to search across your device", color = c.textSecondary, fontSize = 12.5.sp)
                                    }
                                }
                            }
                        } else if (searchMatchingVideos.isEmpty() && searchMatchingFolders.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 48.dp, start = 24.dp, end = 24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(22.dp))
                                            .background(c.glassBg)
                                            .border(1.dp, c.glassBorder, RoundedCornerShape(22.dp))
                                            .padding(horizontal = 24.dp, vertical = 28.dp)
                                    ) {
                                        Icon(Icons.Rounded.SearchOff, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(44.dp))
                                        Spacer(Modifier.height(12.dp))
                                        Text("No Results Found", color = c.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(6.dp))
                                        Text("No folders or videos match \"$searchQuery\"", color = c.textSecondary, fontSize = 12.5.sp)
                                    }
                                }
                            }
                        } else {
                            // 1. Matching Folders Section
                            if (searchMatchingFolders.isNotEmpty()) {
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = if (!c.isDark) Color(0xFF64748B) else c.accentBlue, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("FOLDERS (${searchMatchingFolders.size})", color = c.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                items(searchMatchingFolders, key = { "search_folder_${it.id}" }, contentType = { "folder_row" }) { folder ->
                                    FolderItem(
                                        folder = folder,
                                        isPinned = folder.id in pinnedFolderIds,
                                        horizontalPadding = adaptive.horizontalGutter,
                                        onClick = { openVideoFolder(folder.id, folder.name) },
                                        onLongPress = {
                                            view.performHaptic(HapticType.LIGHT)
                                            folderActionTarget = folder
                                        }
                                    )
                                }
                                item {
                                    Spacer(Modifier.height(8.dp))
                                }
                            }

                            // 2. Matching Videos Section
                            if (searchMatchingVideos.isNotEmpty()) {
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("VIDEOS (${searchMatchingVideos.size})", color = c.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                itemsIndexed(searchMatchingVideos, key = { idx, it -> "search_vid_${idx}_${it.id}" }, contentType = { _, _ -> "search_video" }) { _, video ->
                                    VideoDetailedListItem(
                                        video = video,
                                        isFavorite = favorites.contains(video.uri.toString()),
                                        inSelectionMode = inSelectionMode,
                                        isSelected = selectedVideoIds.contains(video.id),
                                        onClick = {
                                            if (inSelectionMode) {
                                                selectedVideoIds = if (selectedVideoIds.contains(video.id)) selectedVideoIds - video.id else selectedVideoIds + video.id
                                            } else {
                                                com.example.ymediaplayer.player.VideoPlaybackManager.activePlaylistQueue = searchMatchingVideos
                                                onVideoClick(video.uri.toString())
                                            }
                                        },
                                        onLongPress = {
                                            view.performHaptic(HapticType.LIGHT)
                                            if (!inSelectionMode) openVideoActions(video)
                                            else selectedVideoIds = selectedVideoIds + video.id
                                        },
                                        onFavoriteToggle = { toggleFavorite(video.uri.toString()) }
                                    )
                                }
                            }
                        }
                    } else if (activeChip == "All Videos" || activeChip == "Favorites") {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${if (activeChip == "Favorites") "FAVORITES" else "ALL VIDEOS"} (${flatVideos.size})",
                                    color = c.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                                )
                                MediaViewSwitcherMenu(
                                    currentViewType = currentMediaViewType,
                                    onViewTypeSelected = {
                                        currentMediaViewType = it
                                        appPreferences.saveMediaViewType(it)
                                    }
                                )
                            }
                        }
                        if (flatVideos.isEmpty()) {
                            item {
                                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        if (activeChip == "Favorites") "Tap the ♥ on any video to add it here" else "No videos found",
                                        color = c.textSecondary, fontSize = 14.sp
                                    )
                                }
                            }
                        }
                        when (currentMediaViewType) {
                            MediaViewType.DETAILED_LIST -> {
                                itemsIndexed(flatVideos, key = { idx, v -> "flat_det_${idx}_${v.id}" }, contentType = { _, _ -> "flat_det" }) { _, video ->
                                    SwipeableVideoRow(
                                        video = video,
                                        isFavorite = favorites.contains(video.uri.toString()),
                                        inSelectionMode = inSelectionMode,
                                        isSelected = selectedVideoIds.contains(video.id),
                                        onClick = {
                                            com.example.ymediaplayer.player.VideoPlaybackManager.activePlaylistQueue = flatVideos
                                            onVideoClick(video.uri.toString())
                                        },
                                        onLongPress = {
                                            view.performHaptic(HapticType.LIGHT)
                                            if (!inSelectionMode) openVideoActions(video)
                                            else selectedVideoIds = selectedVideoIds + video.id
                                        },
                                        onFavoriteToggle = { toggleFavorite(video.uri.toString()) },
                                        onDelete = { requestVideoDeletion(listOf(video)) },
                                        onShare = {
                                            val intent = fileManager.buildShareIntent(video.uri)
                                            try {
                                                context.startActivity(android.content.Intent.createChooser(intent, "Share video"))
                                            } catch (_: Exception) {
                                                AppToast.show(context, "No app found to share")
                                            }
                                        },
                                        onSelectToggle = {
                                            selectedVideoIds = if (selectedVideoIds.contains(video.id))
                                                selectedVideoIds - video.id else selectedVideoIds + video.id
                                        }
                                    )
                                }
                            }
                            MediaViewType.COMPACT_LIST -> {
                                itemsIndexed(flatVideos, key = { idx, v -> "flat_cmp_${idx}_${v.id}" }, contentType = { _, _ -> "flat_cmp" }) { _, video ->
                                    VideoCompactListItem(
                                        video = video,
                                        isFavorite = favorites.contains(video.uri.toString()),
                                        inSelectionMode = inSelectionMode,
                                        isSelected = selectedVideoIds.contains(video.id),
                                        onClick = {
                                            if (inSelectionMode) {
                                                selectedVideoIds = if (selectedVideoIds.contains(video.id))
                                                    selectedVideoIds - video.id else selectedVideoIds + video.id
                                            } else {
                                                com.example.ymediaplayer.player.VideoPlaybackManager.activePlaylistQueue = flatVideos
                                                onVideoClick(video.uri.toString())
                                            }
                                        },
                                        onLongPress = {
                                            view.performHaptic(HapticType.LIGHT)
                                            if (!inSelectionMode) openVideoActions(video)
                                            else selectedVideoIds = selectedVideoIds + video.id
                                        },
                                        onFavoriteToggle = { toggleFavorite(video.uri.toString()) }
                                    )
                                }
                            }
                            MediaViewType.LARGE_CARD -> {
                                itemsIndexed(flatVideos, key = { idx, v -> "flat_lrg_${idx}_${v.id}" }, contentType = { _, _ -> "flat_lrg" }) { _, video ->
                                    VideoLargeCard(
                                        video = video,
                                        isFavorite = favorites.contains(video.uri.toString()),
                                        inSelectionMode = inSelectionMode,
                                        isSelected = selectedVideoIds.contains(video.id),
                                        onClick = {
                                            if (inSelectionMode) {
                                                selectedVideoIds = if (selectedVideoIds.contains(video.id))
                                                    selectedVideoIds - video.id else selectedVideoIds + video.id
                                            } else {
                                                com.example.ymediaplayer.player.VideoPlaybackManager.activePlaylistQueue = flatVideos
                                                onVideoClick(video.uri.toString())
                                            }
                                        },
                                        onLongPress = {
                                            view.performHaptic(HapticType.LIGHT)
                                            if (!inSelectionMode) openVideoActions(video)
                                            else selectedVideoIds = selectedVideoIds + video.id
                                        },
                                        onFavoriteToggle = { toggleFavorite(video.uri.toString()) }
                                    )
                                }
                            }
                            MediaViewType.GRID_2 -> {
                                val g2Cols = adaptive.videoGrid2Columns
                                itemsIndexed(chunkedFlatGrid2, key = { idx, pair -> "flat_g2_${idx}_${pair.first().id}" }, contentType = { _, _ -> "flat_g2" }) { _, rowVideos ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = adaptive.horizontalGutter, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(if (adaptive.isCompactNarrow) 8.dp else 10.dp)
                                    ) {
                                        for (video in rowVideos) {
                                            Box(modifier = Modifier.weight(1f)) {
                                                VideoGridItem2(
                                                    video = video,
                                                    isFavorite = favorites.contains(video.uri.toString()),
                                                    inSelectionMode = inSelectionMode,
                                                    isSelected = selectedVideoIds.contains(video.id),
                                                    onClick = {
                                                        if (inSelectionMode) {
                                                            selectedVideoIds = if (selectedVideoIds.contains(video.id))
                                                                selectedVideoIds - video.id else selectedVideoIds + video.id
                                                        } else {
                                                            com.example.ymediaplayer.player.VideoPlaybackManager.activePlaylistQueue = flatVideos
                                                            onVideoClick(video.uri.toString())
                                                        }
                                                    },
                                                    onLongPress = {
                                                        view.performHaptic(HapticType.LIGHT)
                                                        if (!inSelectionMode) openVideoActions(video)
                                                        else selectedVideoIds = selectedVideoIds + video.id
                                                    },
                                                    onFavoriteToggle = { toggleFavorite(video.uri.toString()) }
                                                )
                                            }
                                        }
                                        repeat(g2Cols - rowVideos.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                            MediaViewType.GRID_3 -> {
                                val g3Cols = adaptive.videoGrid3Columns
                                itemsIndexed(chunkedFlatGrid3, key = { idx, trio -> "flat_g3_${idx}_${trio.first().id}" }, contentType = { _, _ -> "flat_g3" }) { _, rowVideos ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = adaptive.horizontalGutter, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(if (adaptive.isCompactNarrow) 6.dp else 8.dp)
                                    ) {
                                        for (video in rowVideos) {
                                            Box(modifier = Modifier.weight(1f)) {
                                                VideoGridItem3(
                                                    video = video,
                                                    isFavorite = favorites.contains(video.uri.toString()),
                                                    inSelectionMode = inSelectionMode,
                                                    isSelected = selectedVideoIds.contains(video.id),
                                                    onClick = {
                                                        if (inSelectionMode) {
                                                            selectedVideoIds = if (selectedVideoIds.contains(video.id))
                                                                selectedVideoIds - video.id else selectedVideoIds + video.id
                                                        } else {
                                                            com.example.ymediaplayer.player.VideoPlaybackManager.activePlaylistQueue = flatVideos
                                                            onVideoClick(video.uri.toString())
                                                        }
                                                    },
                                                    onLongPress = {
                                                        view.performHaptic(HapticType.LIGHT)
                                                        if (!inSelectionMode) openVideoActions(video)
                                                        else selectedVideoIds = selectedVideoIds + video.id
                                                    }
                                                )
                                            }
                                        }
                                        repeat(g3Cols - rowVideos.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Fixed non-zero height top anchor prevents Compose from tying index 0 with hdr_folders
                        // if Recently Added / Continue Watching load or update above the folders section.
                        item(key = "video_top_anchor") {
                            Spacer(Modifier.height(1.dp))
                        }

                        // Recently Added (Top Priority)
                        if (recentlyAddedVideos.isNotEmpty() && !isSearching && activeChip == null) {
                            item(key = "hdr_recent") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("RECENTLY ADDED", color = c.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R &&
                                            !android.os.Environment.isExternalStorageManager()
                                        ) {
                                            Text(
                                                "Live DL Access",
                                                color = c.accentGreen,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(c.accentGreen.copy(alpha = 0.14f))
                                                    .clickable {
                                                        val intent = android.content.Intent(
                                                            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                                            android.net.Uri.parse("package:${context.packageName}")
                                                        )
                                                        runCatching { context.startActivity(intent) }.onFailure {
                                                            runCatching {
                                                                context.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                                                            }
                                                        }
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text("${recentlyAddedVideos.size}", fontSize = 11.5.sp, color = c.textSecondary, fontWeight = FontWeight.Medium)
                                        Text(
                                            "See all",
                                            color = c.accentBlue,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { openVideoFolder("recently_added", "Recently Added") }
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            item(key = "row_recent") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(bottom = 6.dp)
                                ) {
                                    itemsIndexed(recentlyAddedVideos, key = { idx, it -> "recent_${idx}_${it.id}" }, contentType = { _, _ -> "recent_video_card" }) { _, video ->
                                        RecentlyAddedVideoCard(
                                            video = video,
                                            appPreferences = appPreferences,
                                            onClick = {
                                                val excludeSec = appPreferences.getExcludeShortClipsSeconds()
                                                val hidden = appPreferences.getHiddenHomeVideos(VideoHomeSection.RECENTLY_ADDED)
                                                val recentSortedQueue = allUniqueVideos.filter { v ->
                                                    v.uri.toString() !in hidden && (excludeSec == 0 || v.duration >= excludeSec * 1000L)
                                                }.sortedWith(
                                                    compareByDescending<VideoItem> { it.dateAdded }.thenByDescending { it.id }
                                                )
                                                com.example.ymediaplayer.player.VideoPlaybackManager.activePlaylistQueue = recentSortedQueue
                                                onVideoClick(video.uri.toString())
                                            },
                                            onLongPress = {
                                                view.performHaptic(HapticType.HEAVY)
                                                if (!inSelectionMode) openVideoActions(video, VideoHomeSection.RECENTLY_ADDED)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Continue Watching
                        if (continueWatchingVideos.isNotEmpty() && !isSearching) {
                            item(key = "hdr_cw") {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("CONTINUE WATCHING", color = c.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("${continueWatchingVideos.size}", fontSize = 11.5.sp, color = c.textSecondary, fontWeight = FontWeight.Medium)
                                            Text(
                                                "See all",
                                                color = c.accentBlue,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable { openVideoFolder("continue_watching", "Continue Watching") }
                                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.padding(bottom = 6.dp)
                                    ) {
                                        items(continueWatchingVideos, key = { "cw_${it.uri}" }, contentType = { "cw_video_card" }) { video ->
                                            ContinueWatchingCard(
                                                video = video,
                                                appPreferences = appPreferences,
                                                onClick = {
                                                com.example.ymediaplayer.player.VideoPlaybackManager.activePlaylistQueue = continueWatchingVideos
                                                onVideoClick(video.uri.toString())
                                            },
                                                onLongPress = {
                                                    view.performHaptic(HapticType.HEAVY)
                                                    if (!inSelectionMode) openVideoActions(video, VideoHomeSection.CONTINUE_WATCHING)
                                                },
                                                onRemove = {
                                                    removeFromHomeSection(video, VideoHomeSection.CONTINUE_WATCHING)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Folders header
                        item(key = "hdr_folders") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = if (!c.isDark) Color(0xFF64748B) else c.accentBlue, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("${displayFolders.size} FOLDERS", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, color = c.textSecondary)
                                }
                                Row(
                                    modifier = Modifier
                                        .then(if (c.isMatte) Modifier else Modifier.shadow(elevation = if (!c.isDark) 2.dp else 6.dp, shape = CircleShape, ambientColor = c.cardShadowColor, spotColor = c.cardShadowColor))
                                        .clip(CircleShape)
                                        .background(if (!c.isDark) SolidColor(Color.White) else if (c.isMatte) SolidColor(c.cardBgElevated) else Brush.verticalGradient(listOf(c.cardBgElevated, c.cardBg)))
                                        .border(0.8.dp, if (!c.isDark) SolidColor(Color(0xFFE2E8F0)) else if (c.isMatte) SolidColor(c.glassBorder) else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow)), CircleShape)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            view.performHaptic(HapticType.LIGHT)
                                            isGridView = !isGridView
                                        },
                                        modifier = Modifier
                                            .size(30.dp)
                                            .holdActionHint {
                                                if (isGridView) "Switch folders to List view (Current: Grid)"
                                                else "Switch folders to Grid view (Current: List)"
                                            }
                                    ) {
                                        Icon(
                                            if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                            contentDescription = "Toggle Layout",
                                            tint = if (isGridView) (if (!c.isDark) Color(0xFF007AFF) else c.accentBlue) else c.textSecondary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    Box(modifier = Modifier.width(1.dp).height(14.dp).background(c.glassBorder))
                                    Box {
                                        IconButton(
                                            onClick = {
                                                view.performHaptic(HapticType.LIGHT)
                                                showSortMenu = true
                                            },
                                            modifier = Modifier
                                                .size(30.dp)
                                                .holdActionHint { "Sort video folders (${sortOrder.displayName})" }
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.Sort,
                                                contentDescription = "Sort",
                                                tint = c.textSecondary,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = showSortMenu,
                                            onDismissRequest = { showSortMenu = false },
                                            containerColor = if (!c.isDark) Color.White else c.dropdownBg,
                                            modifier = Modifier
                                                .border(0.8.dp, if (!c.isDark) Color(0xFFE2E8F0) else c.glassBorder, RoundedCornerShape(18.dp))
                                                .shadow(16.dp, RoundedCornerShape(18.dp), ambientColor = c.cardShadowColor, spotColor = c.cardShadowColor)
                                                .clip(RoundedCornerShape(18.dp))
                                        ) {
                                            Text(
                                                "SORT ORDER",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.5.sp,
                                                color = c.textSecondary,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                            )
                                            HorizontalDivider(color = if (!c.isDark) Color(0xFFF1F5F9) else c.glassBorder)
                                            listOf(
                                                SortOrder.DATE to ("Date Added (Newest)" to Icons.Rounded.Schedule),
                                                SortOrder.DATE_ASC to ("Date Added (Oldest)" to Icons.Rounded.Schedule),
                                                SortOrder.NAME to ("Name (A to Z)" to Icons.Rounded.SortByAlpha),
                                                SortOrder.NAME_DESC to ("Name (Z to A)" to Icons.Rounded.SortByAlpha),
                                                SortOrder.SIZE to ("Size (Largest)" to Icons.Rounded.Storage),
                                                SortOrder.SIZE_ASC to ("Size (Smallest)" to Icons.Rounded.Storage),
                                                SortOrder.DURATION to ("Duration (Longest)" to Icons.Rounded.Schedule),
                                                SortOrder.DURATION_ASC to ("Duration (Shortest)" to Icons.Rounded.Schedule)
                                            ).forEach { (order, pair) ->
                                                val (label, icon) = pair
                                                val isSelected = sortOrder == order
                                                val activeSortColor = if (!c.isDark) Color(0xFF007AFF) else c.accentBlue
                                                DropdownMenuItem(
                                                    leadingIcon = {
                                                        Icon(
                                                            icon,
                                                            contentDescription = null,
                                                            tint = if (isSelected) activeSortColor else c.textSecondary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    },
                                                    text = {
                                                        Text(
                                                            label,
                                                            color = if (isSelected) activeSortColor else c.textPrimary,
                                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                                            fontSize = 13.5.sp
                                                        )
                                                    },
                                                    trailingIcon = {
                                                        if (isSelected) {
                                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = activeSortColor, modifier = Modifier.size(18.dp))
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .padding(horizontal = 6.dp, vertical = 1.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(if (isSelected) activeSortColor.copy(alpha = 0.08f) else Color.Transparent),
                                                    onClick = {
                                                        sortOrder = order
                                                        appPreferences.saveSortOrder(order.name)
                                                        showSortMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Folder items
                        if (isGridView) {
                            val gridCols = adaptive.folderGridColumns
                            items(chunkedGridFolders, key = { "chunk_${it.first().id}" }, contentType = { "folder_grid_row" }) { chunk ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = adaptive.horizontalGutter),
                                    horizontalArrangement = Arrangement.spacedBy(if (adaptive.isCompactNarrow) 8.dp else 10.dp)
                                ) {
                                    for (folder in chunk) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            FolderGridItem(
                                                folder = folder,
                                                isPinned = folder.id in pinnedFolderIds,
                                                onClick = { openVideoFolder(folder.id, folder.name) },
                                                onLongPress = { view.performHaptic(HapticType.LIGHT); folderActionTarget = folder }
                                            )
                                        }
                                    }
                                    repeat(gridCols - chunk.size) { Spacer(modifier = Modifier.weight(1f)) }
                                }
                            }
                        } else if (adaptive.folderListColumns > 1) {
                            val listCols = adaptive.folderListColumns
                            items(chunkedListFolders, key = { "folder_row_${it.first().id}" }, contentType = { "folder_list_row" }) { rowFolders ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = adaptive.horizontalGutter),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    for (folder in rowFolders) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            FolderItem(
                                                folder = folder,
                                                isPinned = folder.id in pinnedFolderIds,
                                                horizontalPadding = 0.dp,
                                                onClick = { openVideoFolder(folder.id, folder.name) },
                                                onLongPress = { view.performHaptic(HapticType.LIGHT); folderActionTarget = folder }
                                            )
                                        }
                                    }
                                    repeat(listCols - rowFolders.size) { Spacer(modifier = Modifier.weight(1f)) }
                                }
                            }
                        } else {
                            items(displayFolders, key = { "folder_${it.id}" }, contentType = { "folder_row" }) { folder ->
                                FolderItem(
                                    folder = folder,
                                    isPinned = folder.id in pinnedFolderIds,
                                    horizontalPadding = adaptive.horizontalGutter,
                                    onClick = { openVideoFolder(folder.id, folder.name) },
                                    onLongPress = { view.performHaptic(HapticType.LIGHT); folderActionTarget = folder }
                                )
                            }
                        }
                    }
                } // end LazyColumn
                } // end Column
                        }
                    }
                }
                    "Music" -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .homeTabPageEffect(pagerState = pagerState, page = page, tab = "Music")
                        ) {
                            MusicScreen(
                                modifier = Modifier.fillMaxSize(),
                                topContentPadding = if (rememberedTopBarPadding > 0.dp) rememberedTopBarPadding else paddingValues.calculateTopPadding(),
                                onFullScreenChanged = { musicPlayerExpanded = it },
                                onBindFullPlayerOverlay = { fullPlayerOverlay = it },
                                hasMediaPermission = hasAudioPermission,
                                onRequestPermission = onRequestPermissions,
                                showFloatingMiniPlayer = false,
                                isTabSelected = currentTab == "Music",
                                showOnlineMusicBadge = showOnlineMusicRedDot,
                                onOnlineMusicViewed = {
                                    appPreferences.markOnlineMusicBadgeSeen()
                                    showOnlineMusicRedDot = false
                                }
                            )
                        }
                    }
                }
            }
        }
        }

        // Floating Nav Pill + Animated Music Playing Indicator in Video Mode
        androidx.compose.animation.AnimatedVisibility(
            visible = !isCinemaDetailOpen,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)) +
                androidx.compose.animation.slideInVertically(
                    animationSpec = androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                ) { it / 2 },
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        ) {
            val density = LocalDensity.current
            val defaultNavPillHeightPx = with(density) { 54.dp.roundToPx() }
            var navPillHeightPx by remember(defaultNavPillHeightPx) { mutableIntStateOf(defaultNavPillHeightPx) }
            val footerBottomPaddingDp = 12.dp
            val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)
            val backdropHeightDp = with(density) {
                ((navPillHeightPx / 2) + footerBottomPaddingDp.roundToPx() + navBarBottomPx).toDp()
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { homeFooterHeightPx = it.height }
            ) {
                HomeNavigationBackdrop(
                    source = homeBackdropLayer,
                    sourcePosition = homeBackdropPosition,
                    tint = neutralHomeBackdropTint(c.isDark, c.baseBackground),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(backdropHeightDp)
                        .align(Alignment.BottomCenter)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(top = 14.dp, bottom = footerBottomPaddingDp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    FloatingMusicMiniPlayer(
                        onOpenMusic = {
                            MainActivity.openMusicTrigger.value = true
                            currentTab = "Music"
                        }
                    )

                    Box(
                        modifier = Modifier.onSizeChanged { navPillHeightPx = it.height }
                    ) {
                        HomeSwitchNavPill(
                            currentTab = currentTab,
                            pagerState = pagerState,
                            isProgrammaticScroll = activeProgrammaticNavToken != 0L,
                            isCompactNarrow = adaptive.isCompactNarrow,
                            showMusicRedDot = showOnlineMusicRedDot,
                            onPillSlideChanged = { sliding, progress ->
                                isPillSliding = sliding
                                pillDragProgress = progress
                            },
                            onSelectTab = { label ->
                                if (currentTab != label) view.performHaptic(HapticType.LIGHT)
                                currentTab = label
                                if (label != "Video") selectedVideoIds = emptySet()
                            }
                        )
                    }
                }
            }
        }
        } // end homeMusicParallax Box

        fullPlayerOverlay?.invoke()
        } // end CompositionLocalProvider

        // Video Context Bottom Sheet
        videoActionTarget?.let { video ->
            ExpandableModalBottomSheet(
                onDismissRequest = { videoActionTarget = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = c.cardBgElevated,
                cornerRadius = 28.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
                    // Header
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(c.glassBg)) {
                            AsyncImage(
                                model = remember(video.uri) { buildVideoThumbnailRequest(context, video.uri, video.duration) },
                                contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(video.title.substringBeforeLast("."), color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(formatSize(video.size), color = c.textSecondary, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = c.glassBorder)
                    Spacer(Modifier.height(8.dp))
                    // Actions
                    VideoActionItem(Icons.Rounded.PlayArrow, "Play", c.accentBlue) { onVideoClick(video.uri.toString()); videoActionTarget = null }
                    VideoActionItem(if (favorites.contains(video.uri.toString())) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        if (favorites.contains(video.uri.toString())) "Remove from Favorites" else "Add to Favorites",
                        if (favorites.contains(video.uri.toString())) Color(0xFFFF4D6D) else c.textPrimary) {
                        toggleFavorite(video.uri.toString()); videoActionTarget = null
                    }
                    VideoActionItem(Icons.Rounded.DriveFileRenameOutline, "Rename", c.textPrimary) { renameVideoTarget = video; videoActionTarget = null }
                    VideoActionItem(Icons.Rounded.Share, "Share", c.textPrimary) {
                        val intent = fileManager.buildShareIntent(video.uri)
                        try {
                            context.startActivity(android.content.Intent.createChooser(intent, "Share video"))
                        } catch (_: Exception) {
                            AppToast.show(context, "No app found to share")
                        }
                        videoActionTarget = null
                    }
                    VideoActionItem(Icons.Rounded.Info, "Video Info", c.textPrimary) { videoInfoTarget = video; videoActionTarget = null }
                    videoActionSection?.let { section ->
                        VideoActionItem(Icons.Rounded.PlaylistRemove, "Remove from this list", c.textPrimary) {
                            removeFromHomeSection(video, section)
                            videoActionTarget = null
                        }
                    }
                    if (appPreferences.getVideoProgress(video.uri.toString()) > 0) {
                        VideoActionItem(Icons.Rounded.History, "Clear Watch Progress", c.textSecondary) {
                            appPreferences.clearVideoProgress(video.uri.toString())
                            refreshTrigger++; videoActionTarget = null
                        }
                    }
                    VideoActionItem(Icons.Rounded.CheckBox, "Select", c.textPrimary) {
                        selectedVideoIds = selectedVideoIds + video.id; videoActionTarget = null
                    }
                    VideoActionItem(Icons.Rounded.Delete, if (hasRecycleBin) "Move to Bin" else "Delete video", Color(0xFFE53935)) { requestVideoDeletion(listOf(video)); videoActionTarget = null }
                }
            }
        }

        // Folder Context Bottom Sheet
        folderActionTarget?.let { folder ->
            val isPinned = appPreferences.isFolderPinned(folder.id)
            ExpandableModalBottomSheet(
                onDismissRequest = { folderActionTarget = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = c.cardBgElevated,
                cornerRadius = 28.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(folder.name, color = c.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text("${folder.videos.size} videos", color = c.textSecondary, fontSize = 12.sp)
                        }
                    }
                    HorizontalDivider(color = c.glassBorder)
                    Spacer(Modifier.height(8.dp))
                    VideoActionItem(Icons.Rounded.FolderOpen, "Open Folder", c.accentBlue) { onFolderClick(folder.id, folder.name); folderActionTarget = null }
                    VideoActionItem(
                        if (isPinned) Icons.Rounded.PushPin else Icons.Rounded.PushPin,
                        if (isPinned) "Unpin from Top" else "Pin to Top", c.textPrimary
                    ) { appPreferences.togglePinFolder(folder.id); refreshTrigger++; folderActionTarget = null }
                    VideoActionItem(Icons.Rounded.Share, "Share All Videos", c.textPrimary) {
                        val uris = folder.videos.map { it.uri }
                        val intent = fileManager.buildShareMultipleIntent(uris)
                        try {
                            context.startActivity(android.content.Intent.createChooser(intent, "Share folder"))
                        } catch (_: Exception) {
                            AppToast.show(context, "No app found to share")
                        }
                        folderActionTarget = null
                    }
                    if (folder.id != "last_played" && folder.id != "all_videos") {
                        VideoActionItem(Icons.Rounded.Delete, if (hasRecycleBin) "Move All to Bin" else "Delete all videos", Color(0xFFE53935)) { if (appPreferences.isConfirmDeleteEnabled()) deleteFolderConfirm = folder else requestVideoDeletion(folder.videos); folderActionTarget = null }
                    }
                }
            }
        }

        // Rename Dialog
        renameVideoTarget?.let { video ->
            val fileName = if (video.uri.scheme == "file") {
                video.uri.path?.takeIf { it.isNotBlank() }?.let { java.io.File(it).name } ?: video.title
            } else video.title
            var newName by remember { mutableStateOf(fileName.substringBeforeLast(".", fileName)) }
            val ext = fileName.substringAfterLast(".", "")
            AlertDialog(
                onDismissRequest = { renameVideoTarget = null },
                modifier = Modifier.premiumGlass(),
                containerColor = Color.Transparent,
                title = { Text("Rename", color = c.textPrimary, fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("New name", color = c.textSecondary) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = c.accentBlue, unfocusedBorderColor = c.glassBorder,
                            focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary, cursorColor = c.accentBlue
                        )
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val finalName = if (ext.isNotEmpty()) "$newName.$ext" else newName
                        coroutineScope.launch {
                            val result = fileManager.renameVideo(video.uri, finalName)
                            handleFileOperation(result)
                        }
                    }) { Text("Rename", color = c.accentBlue) }
                },
                dismissButton = { TextButton(onClick = { renameVideoTarget = null }) { Text("Cancel", color = c.textSecondary) } }
            )
        }

        // Delete Videos Confirm Dialog
        if (deleteVideosConfirm.isNotEmpty()) {
            val count = deleteVideosConfirm.size
            val hasRecycleBin = FileManager.supportsRecycleBin(deleteVideosConfirm.map { it.uri })
            AlertDialog(
                onDismissRequest = { deleteVideosConfirm = emptyList() },
                modifier = Modifier.premiumGlass(),
                containerColor = Color.Transparent,
                title = { Text(if (!hasRecycleBin) "Permanently delete $count video(s)?" else if (count == 1) "Move to Recycle Bin?" else "Move $count Videos to Bin?", color = c.textPrimary, fontWeight = FontWeight.Bold) },
                text = { Text(if (hasRecycleBin) "Videos will be moved to your device's Recycle Bin where they can be restored for a limited time." else "These videos will be permanently deleted and cannot be restored. Some files or Android versions do not support the system Recycle Bin.", color = c.textSecondary) },
                confirmButton = {
                    TextButton(onClick = {
                        val uris = deleteVideosConfirm.map { it.uri }
                        deleteVideosConfirm = emptyList()
                        coroutineScope.launch {
                            pendingDeletedUris = uris
                            val result = fileManager.deleteVideos(uris)
                            handleFileOperation(result)
                        }
                    }) { Text(if (hasRecycleBin) "Move to Bin" else "Delete permanently", color = Color(0xFFE53935)) }
                },
                dismissButton = { TextButton(onClick = { deleteVideosConfirm = emptyList() }) { Text("Cancel", color = c.textSecondary) } }
            )
        }

        // Delete Folder Confirm Dialog
        deleteFolderConfirm?.let { folder ->
            val hasRecycleBin = FileManager.supportsRecycleBin(folder.videos.map { it.uri })
            AlertDialog(
                onDismissRequest = { deleteFolderConfirm = null },
                modifier = Modifier.premiumGlass(),
                containerColor = Color.Transparent,
                title = { Text(if (hasRecycleBin) "Move \"${folder.name}\" to Recycle Bin?" else "Permanently delete folder videos?", color = c.textPrimary, fontWeight = FontWeight.Bold) },
                text = { Text(if (hasRecycleBin) "All ${folder.videos.size} videos in this folder will be moved to your device's Recycle Bin." else "All ${folder.videos.size} videos will be permanently deleted. Your Android version does not support the system Recycle Bin. This cannot be undone.", color = c.textSecondary) },
                confirmButton = {
                    TextButton(onClick = {
                        val uris = folder.videos.map { it.uri }
                        deleteFolderConfirm = null
                        coroutineScope.launch {
                            pendingDeletedUris = uris
                            val result = fileManager.deleteVideos(uris)
                            handleFileOperation(result)
                        }
                    }) { Text(if (hasRecycleBin) "Move All to Bin" else "Delete all permanently", color = Color(0xFFE53935)) }
                },
                dismissButton = { TextButton(onClick = { deleteFolderConfirm = null }) { Text("Cancel", color = c.textSecondary) } }
            )
        }

        // Video Info Sheet
        videoInfoTarget?.let { video ->
            LaunchedEffect(video.id) {
                videoInfoData = fileManager.getVideoInfo(video.uri)
            }
            videoInfoData?.let { info ->
                ExpandableModalBottomSheet(
                    onDismissRequest = { videoInfoTarget = null; videoInfoData = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    modifier = Modifier.premiumGlass(),
                    containerColor = Color.Transparent,
                    cornerRadius = 28.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Video Info", color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            IconButton(
                                onClick = {
                                    val allDetails = buildString {
                                        appendLine("Filename: ${info.filename}")
                                        appendLine("Resolution: ${info.resolution}")
                                        appendLine("Duration: ${formatTime(info.duration)}")
                                        appendLine("File Size: ${formatSize(info.size)}")
                                        appendLine("Format: ${info.mimeType}")
                                        appendLine("Added: ${fileManager.formatDate(info.dateAdded)}")
                                        if (info.path.isNotEmpty()) appendLine("Path: ${info.path}")
                                    }
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("Video Details", allDetails))
                                    AppToast.show(context, "Video details copied")
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy All Details", tint = c.accentBlue, modifier = Modifier.size(19.dp))
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        VideoInfoRow("Filename", info.filename, c)
                        VideoInfoRow("Resolution", info.resolution, c)
                        VideoInfoRow("Duration", formatTime(info.duration), c)
                        VideoInfoRow("File Size", formatSize(info.size), c)
                        VideoInfoRow("Format", info.mimeType, c)
                        VideoInfoRow("Added", fileManager.formatDate(info.dateAdded), c)
                        if (info.path.isNotEmpty()) {
                            VideoInfoRow(
                                label = "Path",
                                value = info.path,
                                c = c,
                                onCopy = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("File Location", info.path))
                                    AppToast.show(context, "Location copied")
                                }
                            )
                        }
                    }
                }
            }
        }

        // Theme Dialog
        if (showThemeDialog) {
            ThemeSelectionDialog(
                currentTheme = themeController.colorTheme,
                onSelectTheme = { themeController.updateColorTheme(it) },
                onDismiss = { showThemeDialog = false }
            )
        }

        if (showCinemaDownloads) {
            MyCinemaDownloadsModal(
                onDismiss = { showCinemaDownloads = false },
                onPlayVideo = { videoPath ->
                    showCinemaDownloads = false
                    val activeHash = TorrentEngine.getActiveTorrent(videoPath)
                    val activeDl = activeHash?.let { TorrentEngine.downloads.value[it] }
                    if (activeDl != null) {
                        TorrentEngine.setSequential(activeDl.id, true)
                        com.example.ymediaplayer.service.MusicService.pauseMusic()
                        com.example.ymediaplayer.ui.VideoPlayerActivity.finishPipIfActive()
                        com.example.ymediaplayer.player.VideoPlaybackManager.releasePlayer()
                        val streamIntent = Intent(context, com.example.ymediaplayer.ui.VideoPlayerActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_VIDEO_URL, videoPath)
                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_VIDEO_TITLE, activeDl.title)
                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_TORRENT_HASH, activeDl.id)
                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_IS_STREAMING, false)
                        }
                        try {
                            context.startActivity(streamIntent)
                        } catch (_: Exception) {
                            AppToast.show(context, "Could not open player")
                        }
                    } else {
                        val fileTitle = java.io.File(videoPath).nameWithoutExtension
                        com.example.ymediaplayer.service.MusicService.pauseMusic()
                        com.example.ymediaplayer.ui.VideoPlayerActivity.finishPipIfActive()
                        com.example.ymediaplayer.player.VideoPlaybackManager.releasePlayer()
                        val playIntent = Intent(context, com.example.ymediaplayer.ui.VideoPlayerActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_VIDEO_URL, videoPath)
                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_VIDEO_TITLE, fileTitle)
                            putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_IS_STREAMING, false)
                        }
                        try {
                            context.startActivity(playIntent)
                        } catch (_: Exception) {
                            AppToast.show(context, "Could not open player")
                        }
                    }
                }
            )
        }

        // ─── Instant Color Theme Palette Capsule HUD ────────────────────────
        AnimatedVisibility(
            visible = paletteHudTheme != null,
            enter = fadeIn(tween(90)) + scaleIn(initialScale = 0.88f, animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioMediumBouncy)),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.92f, animationSpec = tween(140)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 10.dp)
        ) {
            paletteHudTheme?.let { theme ->
                val hudAccentColor = if (!c.isDark) {
                    when (theme) {
                        com.example.ymediaplayer.ui.PlayerTheme.WHITE -> Color(0xFF0F172A)
                        com.example.ymediaplayer.ui.PlayerTheme.YELLOW -> Color(0xFFD97706)
                        else -> theme.primaryAccent
                    }
                } else theme.primaryAccent

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (!c.isDark) Color.White.copy(alpha = 0.96f) else Color(0xEE141622),
                    border = BorderStroke(1.dp, if (!c.isDark) Color(0xFFE2E8F0) else hudAccentColor.copy(alpha = 0.65f)),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(theme.previewGradient))
                                .border(0.6.dp, if (!c.isDark) Color(0xFFCBD5E1) else Color.White.copy(0.4f), CircleShape)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = theme.displayName,
                            color = if (!c.isDark) hudAccentColor else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

/**
 * Applies a fluid perspective slide transition with subtle depth scaling and neutral
 * edge shading while swiping or switching between MYCinema, Video, and Music tabs.
 */
private fun Modifier.homeTabPageEffect(
    pagerState: androidx.compose.foundation.pager.PagerState,
    page: Int,
    @Suppress("UNUSED_PARAMETER") tab: String
): Modifier = this
    .graphicsLayer {
        val rawOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
            .coerceIn(-1f, 1f)
        val absOffset = kotlin.math.abs(rawOffset)
        val eased = absOffset * absOffset * (3f - 2f * absOffset)
        cameraDistance = 16f * density
        val s = 1f - 0.075f * eased
        scaleX = s
        scaleY = s
        rotationY = -rawOffset * 7.5f
        translationX = -rawOffset * size.width * 0.14f
        alpha = (1f - 0.22f * eased).coerceIn(0.72f, 1f)
    }
    .drawWithContent {
        drawContent()
        val rawOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
            .coerceIn(-1f, 1f)
        val absOffset = kotlin.math.abs(rawOffset)
        if (absOffset > 0.01f) {
            val eased = absOffset * absOffset * (3f - 2f * absOffset)
            drawRect(color = Color.Black.copy(alpha = 0.10f * eased))
        }
    }

// ═══════════════════════════════════════════════════════════════════════════════
// BACKGROUND
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
internal fun CanvasBg() {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val appPreferences = remember(context) { AppPreferences(context) }
    val glowVersion = appPreferences.lastProgressUpdate.longValue
    val glowStrength = remember(glowVersion) { appPreferences.getAmbientGlowStrength() }
    val glowSpread = remember(glowVersion) { appPreferences.getAmbientGlowSpread() }
    val glowSaturation = remember(glowVersion) { appPreferences.getAmbientGlowSaturation() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.baseBackground)
            .drawBehind {
                drawAmbientBackdropGlow(
                    isDark = c.isDark,
                    isMatte = c.isMatte,
                    baseBackground = c.baseBackground,
                    accentPrimary = c.accentBlue,
                    accentSecondary = c.accentGreen,
                    glowStrength = glowStrength,
                    glowSpread = glowSpread,
                    glowSaturation = glowSaturation,
                    secondaryCenterXFraction = 0.88f,
                    secondaryCenterYFraction = 0.72f
                )
            }
    )
}

// ═══════════════════════════════════════════════════════════════════════════════
// MULTI-SELECT TOP BAR
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
private fun MultiSelectTopBar(
    selectedCount: Int,
    onClearSelection: () -> Unit,
    onDeleteSelected: () -> Unit,
    onShareSelected: () -> Unit,
    onSelectAll: () -> Unit
) {
    val c = LocalAppColors.current
    Column(modifier = Modifier.fillMaxWidth().background(if (c.isMatte) c.baseBackground else c.topBarScrim)) {
        Row(
            modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClearSelection) {
                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = c.textPrimary)
            }
            Text("$selectedCount selected", color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = onSelectAll) { Text("Select All", color = c.accentBlue) }
            IconButton(onClick = onShareSelected) { Icon(Icons.Rounded.Share, contentDescription = "Share", tint = c.textPrimary) }
            IconButton(onClick = onDeleteSelected) { Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color(0xFFE53935)) }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// CHIP
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
private fun ChipItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    isSelected: Boolean,
    count: Int? = null,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    val view = LocalView.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(if (c.isMatte) Modifier else Modifier.shadow(
                elevation = if (isSelected) 8.dp else 4.dp,
                shape = CircleShape,
                ambientColor = if (isSelected) c.accentBlue.copy(0.45f) else c.cardShadowColor,
                spotColor = if (isSelected) c.accentBlue.copy(0.55f) else c.cardShadowColor
            ))
            .clip(CircleShape)
            .background(
                if (isSelected) Brush.verticalGradient(listOf(Color(0xFF353848), Color(0xFF2B2E3C)))
                else Brush.verticalGradient(listOf(Color(0xFF282A36), Color(0xFF20222C)))
            )
            .border(
                width = 1.dp,
                brush = if (isSelected) SolidColor(c.accentBlue.copy(alpha = 0.65f))
                else SolidColor(Color.White.copy(alpha = 0.10f)),
                shape = CircleShape
            )
            .bounceClick {
                view.performHaptic(HapticType.LIGHT)
                onClick()
            }
            .padding(start = 14.dp, end = if (count != null && count > 0) 8.dp else 14.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = if (isSelected) c.accentBlue else c.textSecondary, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = if (isSelected) Color.White else c.textSecondary, fontSize = 13.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium)
        if (count != null && count > 0) {
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF1E202A))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = count.toString(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.accentBlue
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// CLEAN TEXT (No text border/stroke, crisp typography)
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
internal fun OutlinedText(
    text: String,
    modifier: Modifier = Modifier,
    fillColor: Color = Color.White,
    outlineColor: Color = Color.Transparent,
    strokeWidth: Float = 0f,
    fontSize: TextUnit = 10.sp,
    fontWeight: FontWeight = FontWeight.Bold,
    fontFamily: FontFamily? = null,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Clip
) {
    Text(
        text = text,
        color = fillColor,
        fontSize = fontSize,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        maxLines = maxLines,
        overflow = overflow,
        modifier = modifier
    )
}

// ═══════════════════════════════════════════════════════════════════════════════
// CONTINUE WATCHING CARD
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
private fun ContinueWatchingCard(
    video: VideoItem,
    appPreferences: AppPreferences,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val adaptive = rememberAdaptiveLayout()
    val cardWidth = adaptive.carouselCardWidth(narrow = 152.dp, standard = 172.dp, tablet = 204.dp)
    val cardHeight = when {
        adaptive.isCompactNarrow -> 98.dp
        adaptive.isTablet -> 126.dp
        else -> 110.dp
    }
    val progressRev = appPreferences.lastProgressUpdate.longValue
    val progress = remember(video.uri, progressRev) { appPreferences.getVideoProgress(video.uri.toString()) }
    val dur = remember(video.uri, video.duration, progressRev) {
        if (video.duration > 0L) video.duration else appPreferences.getVideoDuration(video.uri.toString())
    }
    val ratio = if (dur > 0L) (progress.toFloat() / dur).coerceIn(0f, 1f) else 0f
    val pct = (ratio * 100).toInt()
    val cornerStyle = remember(progressRev) { appPreferences.getUiCornerStyle() }
    val cornerRadius = when (cornerStyle) {
        "SLEEK" -> 14.dp
        "EXTRA" -> 26.dp
        else -> 18.dp
    }
    val cardShape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

    Box(
        modifier = Modifier
            .width(cardWidth)
            .height(cardHeight)
            .then(if (c.isMatte) Modifier else Modifier.shadow(
                elevation = 8.dp,
                shape = cardShape,
                ambientColor = c.cardShadowColor,
                spotColor = c.cardShadowColor
            ))
            .clip(cardShape)
            .background(if (c.isMatte) SolidColor(c.cardBg) else Brush.verticalGradient(listOf(c.cardBgElevated, c.cardBg)))
            .border(
                width = 1.6.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.65f),
                        c.accentBlue,
                        c.accentBlue.copy(alpha = 0.45f)
                    )
                ),
                shape = cardShape
            )
            .bounceClick(onClick = onClick, onLongClick = onLongPress)
    ) {
        val cachedSnapshot by produceState<java.io.File?>(initialValue = null, video.uri, progress) {
            value = withContext(Dispatchers.IO) { getCachedFrameThumbnail(context, video.uri.toString()) }
        }
        AsyncImage(
            model = remember(video.uri, progress, cachedSnapshot) {
                cachedSnapshot ?: buildVideoThumbnailRequest(context, video.uri, video.duration, positionMs = progress)
            },
            contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
        )
        // Top scrim & title (swapped with bottom)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(42.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.88f), Color.Transparent)))
        )
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(start = 7.dp, end = 5.dp, top = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (video.bucketName.equals("MYCinema", ignoreCase = true) || video.relativePath.contains("MYCinema", ignoreCase = true) || video.uri.toString().startsWith("http")) {
                Box(
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFE50914).copy(alpha = 0.88f))
                        .padding(horizontal = 4.dp, vertical = 1.5.dp)
                ) {
                    Text(
                        text = "🍿",
                        fontSize = 8.sp
                    )
                }
            }
            Text(
                text = video.title.substringBeforeLast("."),
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (onRemove != null) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable { onRemove() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Remove",
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
        // Center subtle frosted play pill to make resume intent obvious
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(32.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
                .border(0.8.dp, Color.White.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        // Bottom right duration + percentage badge with frosted blur background (swapped with top)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 6.dp, bottom = 9.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.65f))
                .border(0.6.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(6.dp))
                .padding(horizontal = 5.dp, vertical = 2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (dur > 0L) {
                    Text(
                        text = formatTime(dur),
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "•",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "$pct%",
                    color = c.accentBlue,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        // Bold Watch Progress bar
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(5.dp)
                .background(Color.Black.copy(alpha = 0.65f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(ratio)
                    .height(5.dp)
                    .clip(RoundedCornerShape(topEnd = 2.5.dp, bottomEnd = 2.5.dp))
                    .background(c.accentBlue)
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// RECENTLY ADDED CARD
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
private fun RecentlyAddedVideoCard(
    video: VideoItem,
    appPreferences: AppPreferences,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val adaptive = rememberAdaptiveLayout()
    val cardWidth = adaptive.carouselCardWidth(narrow = 152.dp, standard = 172.dp, tablet = 204.dp)
    val cardHeight = when {
        adaptive.isCompactNarrow -> 98.dp
        adaptive.isTablet -> 126.dp
        else -> 110.dp
    }
    val progressRev = appPreferences.lastProgressUpdate.longValue
    val progress = remember(video.uri, progressRev) { appPreferences.getVideoProgress(video.uri.toString()) }
    val cornerStyle = remember(progressRev) { appPreferences.getUiCornerStyle() }
    val cornerRadius = when (cornerStyle) {
        "SLEEK" -> 14.dp
        "EXTRA" -> 26.dp
        else -> 18.dp
    }
    val cardShape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

    Box(
        modifier = Modifier
            .width(cardWidth)
            .height(cardHeight)
            .then(if (c.isMatte) Modifier else Modifier.shadow(
                elevation = 8.dp,
                shape = cardShape,
                ambientColor = c.cardShadowColor,
                spotColor = c.cardShadowColor
            ))
            .clip(cardShape)
            .background(if (c.isMatte) SolidColor(c.cardBg) else Brush.verticalGradient(listOf(c.cardBgElevated, c.cardBg)))
            .border(
                width = 1.4.dp,
                brush = if (c.isMatte) {
                    SolidColor(c.glassBorder)
                } else if (progress > 0) Brush.verticalGradient(listOf(Color.White.copy(0.5f), c.accentBlue.copy(0.7f)))
                else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow)),
                shape = cardShape
            )
            .bounceClick(onClick = onClick, onLongClick = onLongPress)
    ) {
        val cachedSnapshot by produceState<java.io.File?>(initialValue = null, video.uri, progress) {
            value = withContext(Dispatchers.IO) { getCachedFrameThumbnail(context, video.uri.toString()) }
        }
        AsyncImage(
            model = remember(video.uri, progress, cachedSnapshot) {
                cachedSnapshot ?: buildVideoThumbnailRequest(context, video.uri, video.duration, positionMs = progress)
            },
            contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
        )
        // Top scrim & title (swapped with bottom)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(42.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.88f), Color.Transparent)))
        )
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(start = 7.dp, end = 7.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (video.bucketName.equals("MYCinema", ignoreCase = true) || video.relativePath.contains("MYCinema", ignoreCase = true) || video.uri.toString().startsWith("http")) {
                Box(
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFE50914).copy(alpha = 0.88f))
                        .padding(horizontal = 4.dp, vertical = 1.5.dp)
                ) {
                    Text(
                        text = "🍿",
                        fontSize = 8.sp
                    )
                }
            }
            Text(
                text = video.title.substringBeforeLast("."),
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        // Live Downloading Badge (bottom left) when file is actively downloading
        if (video.isDownloading) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 6.dp, bottom = if (progress > 0 && video.duration > 0) 9.dp else 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF065F46).copy(alpha = 0.88f))
                    .border(0.6.dp, Color(0xFF34D399).copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (video.size > 0L) "DL · ${formatSize(video.size)}" else "DL",
                    color = Color(0xFFA7F3D0),
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
        // Bottom right duration badge with frosted blur background (swapped with top)
        if (video.duration > 0L) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 6.dp, bottom = if (progress > 0) 9.dp else 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = formatTime(video.duration),
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
        if (progress > 0 && video.duration > 0) {
            val ratio = (progress.toFloat() / video.duration).coerceIn(0f, 1f)
            // Bold Watch Progress bar
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(5.dp)
                    .background(Color.Black.copy(alpha = 0.65f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(ratio)
                        .height(5.dp)
                        .clip(RoundedCornerShape(topEnd = 2.5.dp, bottomEnd = 2.5.dp))
                        .background(c.accentBlue)
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// FOLDER ITEM (3D sculpted card + stacked 3D folder thumbnail)
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
private fun FolderPreviewPageCard(
    video: VideoItem,
    rotationDeg: Float,
    cornerRadius: androidx.compose.ui.unit.Dp,
    borderWidth: androidx.compose.ui.unit.Dp,
    shadowElevation: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val pageBorder = Color.White.copy(alpha = if (c.isDark) 0.50f else 0.95f)
    val pageFallbackBg = if (c.isDark) Color(0xFF22283A) else Color(0xFFEAF0F8)
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .graphicsLayer { rotationZ = rotationDeg }
            .shadow(shadowElevation, shape, clip = false)
            .clip(shape)
            .background(pageFallbackBg)
            .border(borderWidth, pageBorder, shape)
    ) {
        AsyncImage(
            model = remember(video.uri) {
                buildVideoThumbnailRequest(context, video.uri, video.duration)
            },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun FolderStackedPreviewIcon(
    folder: VideoFolder,
    folderAccent: Color,
    isAllVideos: Boolean,
    isFavorites: Boolean,
    isHistory: Boolean
) {
    val c = LocalAppColors.current
    val previewVideos = remember(folder.videos) { folder.videos.take(3) }
    val tabColorTop = folderAccent.copy(alpha = if (c.isDark) 0.72f else 0.62f)
    val tabColorBottom = if (c.isDark) Color(0xFF1A2032) else Color(0xFFD6E2F5)
    val backRim = Color.White.copy(alpha = if (c.isDark) 0.24f else 0.85f)

    Box(
        modifier = Modifier.size(width = 60.dp, height = 54.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        // Sculpted continuous folder backplate + asymmetric tab ear
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    val tabW = w * 0.42f
                    val tabH = h * 0.15f
                    val r = 10.dp.toPx()
                    val tabR = 5.dp.toPx()

                    val folderPath = Path().apply {
                        moveTo(0f, tabR)
                        quadraticTo(0f, 0f, tabR, 0f)
                        lineTo(tabW - tabR, 0f)
                        quadraticTo(tabW, 0f, tabW + tabR * 0.8f, tabH * 0.55f)
                        lineTo(tabW + tabR * 1.4f, tabH)
                        lineTo(w - r, tabH)
                        quadraticTo(w, tabH, w, tabH + r)
                        lineTo(w, h - r)
                        quadraticTo(w, h, w - r, h)
                        lineTo(r, h)
                        quadraticTo(0f, h, 0f, h - r)
                        close()
                    }
                    drawPath(
                        path = folderPath,
                        brush = Brush.verticalGradient(listOf(tabColorTop, tabColorBottom))
                    )
                    drawPath(
                        path = folderPath,
                        color = backRim,
                        style = Stroke(width = 0.9.dp.toPx())
                    )
                }
        )

        // Stacked "pages" peeking out of the folder pocket when videos exist
        when (previewVideos.size) {
            0 -> Unit
            1 -> {
                FolderPreviewPageCard(
                    video = previewVideos[0],
                    rotationDeg = -1.5f,
                    cornerRadius = 6.dp,
                    borderWidth = 0.9.dp,
                    shadowElevation = 2.5.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp)
                        .size(width = 44.dp, height = 32.dp)
                )
            }
            2 -> {
                FolderPreviewPageCard(
                    video = previewVideos[1],
                    rotationDeg = -7f,
                    cornerRadius = 6.dp,
                    borderWidth = 0.9.dp,
                    shadowElevation = 2.5.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 7.dp, top = 8.dp)
                        .size(width = 38.dp, height = 30.dp)
                )
                FolderPreviewPageCard(
                    video = previewVideos[0],
                    rotationDeg = 4.5f,
                    cornerRadius = 6.dp,
                    borderWidth = 0.9.dp,
                    shadowElevation = 2.5.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 6.dp, top = 11.dp)
                        .size(width = 40.dp, height = 31.dp)
                )
            }
            else -> {
                // 3 fanned pages tucked inside like real documents/photos in a folder
                FolderPreviewPageCard(
                    video = previewVideos[2],
                    rotationDeg = 7.5f,
                    cornerRadius = 6.dp,
                    borderWidth = 0.9.dp,
                    shadowElevation = 2.5.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 5.dp, top = 7.dp)
                        .size(width = 36.dp, height = 29.dp)
                )
                FolderPreviewPageCard(
                    video = previewVideos[1],
                    rotationDeg = -7.5f,
                    cornerRadius = 6.dp,
                    borderWidth = 0.9.dp,
                    shadowElevation = 2.5.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 5.dp, top = 9.dp)
                        .size(width = 36.dp, height = 29.dp)
                )
                FolderPreviewPageCard(
                    video = previewVideos[0],
                    rotationDeg = -0.8f,
                    cornerRadius = 6.dp,
                    borderWidth = 0.9.dp,
                    shadowElevation = 2.5.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                        .size(width = 41.dp, height = 31.dp)
                )
            }
        }

        // Front translucent satin folder pocket holding the pages inside
        val pocketShape = RoundedCornerShape(
            topStart = 7.dp,
            topEnd = 7.dp,
            bottomStart = 10.dp,
            bottomEnd = 10.dp
        )
        val pocketFill = if (c.isDark) {
            Brush.verticalGradient(
                listOf(
                    Color(0xD42A3248),
                    Color(0xF0171C2A)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color(0xD8FFFFFF),
                    Color(0xF0E6EEF9)
                )
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(if (previewVideos.isNotEmpty()) 27.dp else 44.dp)
                .clip(pocketShape)
                .background(pocketFill)
                .background(folderAccent.copy(alpha = if (c.isDark) 0.14f else 0.08f))
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (c.isDark) 0.40f else 0.96f),
                            Color.White.copy(alpha = if (c.isDark) 0.10f else 0.35f)
                        )
                    ),
                    shape = pocketShape
                ),
            contentAlignment = Alignment.Center
        ) {
            // Subtle pocket lip sheen
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (c.isDark) 0.16f else 0.45f),
                                Color.Transparent
                            )
                        )
                    )
            )

            when {
                isAllVideos -> {
                    Icon(
                        Icons.Rounded.VideoLibrary,
                        contentDescription = null,
                        tint = if (!c.isDark) Color(0xFF007AFF) else folderAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                isFavorites -> {
                    Icon(
                        Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = Color(0xFFFF2A6D),
                        modifier = Modifier.size(15.dp)
                    )
                }
                isHistory -> {
                    Icon(
                        Icons.Rounded.History,
                        contentDescription = null,
                        tint = folderAccent,
                        modifier = Modifier.size(15.dp)
                    )
                }
                previewVideos.isEmpty() -> {
                    Icon(
                        Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = c.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                else -> {
                    // Subtle embossed pocket grip detail for normal video folders
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (c.isDark) 0.24f else 0.65f))
                    )
                }
            }
        }
    }
}

@Composable
fun FolderItem(
    folder: VideoFolder,
    isPinned: Boolean = false,
    onClick: () -> Unit,
    onLongPress: () -> Unit = {},
    horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp
) {
    val c = LocalAppColors.current
    val isAllVideos = folder.id == "all_videos"
    val isFavorites = folder.id == "favorites"
    val isHistory = isAllVideos || isFavorites || folder.id == "last_played" || folder.id == "recently_added" || folder.id == "continue_watching"
    val context = LocalContext.current

    val totalFolderSize = remember(folder.videos) { folder.videos.sumOf { it.size } }
    val relativePath = folder.videos.firstOrNull()?.relativePath?.trim('/') ?: ""
    val cleanLocation = remember(relativePath, folder.name) {
        when {
            relativePath.contains("WhatsApp", ignoreCase = true) -> "WhatsApp Media"
            relativePath.contains("Telegram", ignoreCase = true) -> "Telegram"
            relativePath.contains("DCIM", ignoreCase = true) || relativePath.contains("Camera", ignoreCase = true) -> "Camera"
            relativePath.contains("Download", ignoreCase = true) -> "Downloads"
            relativePath.contains("Movies", ignoreCase = true) -> "Movies"
            relativePath.contains("Pictures", ignoreCase = true) -> "Pictures"
            relativePath.contains("Screenshots", ignoreCase = true) -> "Screenshots"
            isHistory -> ""
            relativePath.isNotBlank() && !relativePath.contains("com.") -> {
                val parts = relativePath.split('/').filter { it.isNotBlank() && !it.equals(folder.name, ignoreCase = true) }
                parts.lastOrNull() ?: "Internal storage"
            }
            else -> "Internal storage"
        }
    }
    val subtitleText = remember(cleanLocation, isHistory, totalFolderSize) {
        buildString {
            if (cleanLocation.isNotEmpty() && !isHistory) {
                append(cleanLocation)
                append(" · ")
            }
            append(formatSize(totalFolderSize))
        }
    }

    val appPreferences = remember(context) { AppPreferences(context) }
    val progressRev = appPreferences.lastProgressUpdate.longValue
    val cornerRadius = when (remember(progressRev) { appPreferences.getUiCornerStyle() }) {
        "SLEEK" -> 16.dp
        "EXTRA" -> 28.dp
        else -> 22.dp
    }
    val folderAccent = when {
        isFavorites -> Color(0xFFFF2A6D)
        isAllVideos || isHistory -> c.accentBlue
        else -> c.accentBlue
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 4.dp)
            .then(
                if (c.isMatte) Modifier
                else Modifier.shadow(
                    elevation = if (!c.isDark) 5.dp else 10.dp,
                    shape = RoundedCornerShape(cornerRadius),
                    ambientColor = if (c.isDark) Color.Black.copy(alpha = 0.72f) else c.cardShadowColor,
                    spotColor = if (c.isDark) Color.Black.copy(alpha = 0.85f) else c.cardShadowColor
                )
            )
            .clip(RoundedCornerShape(cornerRadius))
            .liquidFolderGlass(cornerRadius)
            .bounceClick(
                scaleDown = 0.982f,
                onLongClick = onLongPress,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FolderStackedPreviewIcon(
                folder = folder,
                folderAccent = folderAccent,
                isAllVideos = isAllVideos,
                isFavorites = isFavorites,
                isHistory = isHistory
            )
            Spacer(Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    folder.name,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitleText.isNotEmpty()) {
                    Text(
                        subtitleText,
                        fontSize = 11.5.sp,
                        color = c.textSecondary.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = folder.videos.size.toString(),
                color = if (!c.isDark) Color(0xFF475569) else c.textSecondary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Spacer(Modifier.width(7.dp))
            Icon(
                Icons.AutoMirrored.Rounded.ArrowForwardIos,
                contentDescription = null,
                tint = if (!c.isDark) Color(0xFF94A3B8) else c.textSecondary.copy(alpha = 0.55f),
                modifier = Modifier.size(13.dp)
            )
        }

        if (isPinned) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 7.dp, top = 7.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(c.cardBgElevated)
                    .border(0.8.dp, c.glassBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.PushPin,
                    contentDescription = "Pinned",
                    tint = c.accentBlue,
                    modifier = Modifier.size(10.dp).rotate(-35f)
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// FOLDER GRID ITEM (3D folder tab + beveled mosaic)
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun FolderGridItem(
    folder: VideoFolder,
    isPinned: Boolean = false,
    onClick: () -> Unit,
    onLongPress: () -> Unit = {}
) {
    val c = LocalAppColors.current
    val isAllVideos = folder.id == "all_videos"
    val isFavorites = folder.id == "favorites"
    val isHistory = isAllVideos || isFavorites || folder.id == "last_played" || folder.id == "recently_added" || folder.id == "continue_watching"
    val context = LocalContext.current
    val previewVideos = folder.videos.take(4)

    val appPreferences = remember(context) { AppPreferences(context) }
    val gridCornerRadius = when (appPreferences.getUiCornerStyle()) {
        "SLEEK" -> 14.dp
        "EXTRA" -> 26.dp
        else -> 20.dp
    }
    val folderAccent = if (isFavorites) Color(0xFFFF2A6D) else c.accentBlue

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .bounceClick(
                scaleDown = 0.97f,
                onLongClick = onLongPress,
                onClick = onClick
            )
    ) {
        // 3D Folder Ear Tab sitting cleanly atop the folder body
        Box(
            modifier = Modifier
                .padding(start = 14.dp)
                .width(56.dp)
                .height(8.dp)
                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 10.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            folderAccent.copy(alpha = if (c.isDark) 0.50f else 0.35f),
                            c.cardBgElevated
                        )
                    )
                )
                .border(
                    0.9.dp,
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (c.isDark) 0.32f else 0.90f),
                            Color.Transparent
                        )
                    ),
                    RoundedCornerShape(topStart = 8.dp, topEnd = 10.dp)
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (c.isMatte) Modifier
                    else Modifier.shadow(
                        elevation = if (!c.isDark) 6.dp else 11.dp,
                        shape = RoundedCornerShape(gridCornerRadius),
                        ambientColor = if (c.isDark) Color.Black.copy(alpha = 0.72f) else c.cardShadowColor,
                        spotColor = if (c.isDark) Color.Black.copy(alpha = 0.85f) else c.cardShadowColor
                    )
                )
                .clip(RoundedCornerShape(gridCornerRadius))
                .liquidFolderGlass(gridCornerRadius)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Stacked pages inside a folder pocket preview
                val previewPages = remember(folder.videos) { folder.videos.take(3) }
                val innerRadius = (gridCornerRadius - 6.dp).coerceAtLeast(10.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, top = 8.dp)
                        .height(94.dp)
                        .clip(RoundedCornerShape(innerRadius))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    folderAccent.copy(alpha = if (c.isDark) 0.20f else 0.14f),
                                    if (c.isDark) Color(0xFF141824) else Color(0xFFE7EFFA)
                                )
                            )
                        )
                        .border(
                            0.9.dp,
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = if (c.isDark) 0.24f else 0.85f),
                                    c.glassBorder
                                )
                            ),
                            RoundedCornerShape(innerRadius)
                        )
                ) {
                    when (previewPages.size) {
                        0 -> Unit
                        1 -> {
                            FolderPreviewPageCard(
                                video = previewPages[0],
                                rotationDeg = -1.2f,
                                cornerRadius = 9.dp,
                                borderWidth = 1.dp,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 10.dp)
                                    .fillMaxWidth(0.80f)
                                    .height(64.dp)
                            )
                        }
                        2 -> {
                            FolderPreviewPageCard(
                                video = previewPages[1],
                                rotationDeg = -5.5f,
                                cornerRadius = 9.dp,
                                borderWidth = 1.dp,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = 10.dp, top = 7.dp)
                                    .fillMaxWidth(0.70f)
                                    .height(60.dp)
                            )
                            FolderPreviewPageCard(
                                video = previewPages[0],
                                rotationDeg = 4f,
                                cornerRadius = 9.dp,
                                borderWidth = 1.dp,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 10.dp, top = 12.dp)
                                    .fillMaxWidth(0.72f)
                                    .height(62.dp)
                            )
                        }
                        else -> {
                            FolderPreviewPageCard(
                                video = previewPages[2],
                                rotationDeg = 6.5f,
                                cornerRadius = 9.dp,
                                borderWidth = 1.dp,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 8.dp, top = 6.dp)
                                    .fillMaxWidth(0.66f)
                                    .height(58.dp)
                            )
                            FolderPreviewPageCard(
                                video = previewPages[1],
                                rotationDeg = -6.5f,
                                cornerRadius = 9.dp,
                                borderWidth = 1.dp,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = 8.dp, top = 9.dp)
                                    .fillMaxWidth(0.66f)
                                    .height(58.dp)
                            )
                            FolderPreviewPageCard(
                                video = previewPages[0],
                                rotationDeg = -0.8f,
                                cornerRadius = 9.dp,
                                borderWidth = 1.dp,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 14.dp)
                                    .fillMaxWidth(0.76f)
                                    .height(62.dp)
                            )
                        }
                    }

                    // Translucent front folder pocket lip across the bottom half
                    val pocketShape = RoundedCornerShape(
                        topStart = 9.dp,
                        topEnd = 9.dp,
                        bottomStart = innerRadius,
                        bottomEnd = innerRadius
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(if (previewPages.isNotEmpty()) 38.dp else 94.dp)
                            .clip(pocketShape)
                            .background(
                                if (c.isDark) Brush.verticalGradient(listOf(Color(0xCE283044), Color(0xEC161A27)))
                                else Brush.verticalGradient(listOf(Color(0xD4FFFFFF), Color(0xEDE6EEF9)))
                            )
                            .background(folderAccent.copy(alpha = if (c.isDark) 0.12f else 0.08f))
                            .border(
                                width = 0.9.dp,
                                brush = Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = if (c.isDark) 0.36f else 0.94f),
                                        Color.Transparent
                                    )
                                ),
                                shape = pocketShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isAllVideos -> Icon(
                                Icons.Rounded.VideoLibrary,
                                contentDescription = null,
                                tint = if (!c.isDark) Color(0xFF007AFF) else folderAccent,
                                modifier = Modifier.size(if (previewPages.isNotEmpty()) 20.dp else 34.dp)
                            )
                            isFavorites -> Icon(
                                Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = Color(0xFFFF2A6D),
                                modifier = Modifier.size(if (previewPages.isNotEmpty()) 19.dp else 34.dp)
                            )
                            isHistory -> Icon(
                                Icons.Rounded.History,
                                contentDescription = null,
                                tint = folderAccent,
                                modifier = Modifier.size(if (previewPages.isNotEmpty()) 19.dp else 34.dp)
                            )
                            previewPages.isEmpty() -> Icon(
                                Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = c.textSecondary,
                                modifier = Modifier.size(34.dp)
                            )
                            else -> Box(
                                modifier = Modifier
                                    .width(24.dp)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = if (c.isDark) 0.24f else 0.65f))
                            )
                        }
                    }
                }
                // Info row (plain count number, no box card)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        folder.name,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${folder.videos.size}",
                        fontSize = 12.5.sp,
                        color = if (!c.isDark) Color(0xFF475569) else c.textSecondary,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }

            if (isPinned) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 10.dp, top = 10.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(c.cardBgElevated)
                        .border(0.8.dp, c.glassBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        tint = c.accentBlue,
                        modifier = Modifier.size(10.dp).rotate(-35f)
                    )
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// SWIPEABLE VIDEO ROW
// ═══════════════════════════════════════════════════════════════════════════════
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableVideoRow(
    video: VideoItem,
    isFavorite: Boolean,
    inSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onFavoriteToggle: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onSelectToggle: () -> Unit
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> { onDelete(); false }
                SwipeToDismissBoxValue.StartToEnd -> { onShare(); false }
                else -> false
            }
        }
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromEndToStart = !inSelectionMode,
        enableDismissFromStartToEnd = !inSelectionMode,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val bgColor by animateColorAsState(
                when (direction) {
                    SwipeToDismissBoxValue.EndToStart -> Color(0xFFE53935)
                    SwipeToDismissBoxValue.StartToEnd -> Color(0xFF1565C0)
                    else -> Color.Transparent
                }, label = "swipe_bg"
            )
            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 5.dp)
                    .clip(RoundedCornerShape(18.dp)).background(bgColor),
                contentAlignment = if (direction == SwipeToDismissBoxValue.EndToStart) Alignment.CenterEnd else Alignment.CenterStart
            ) {
                when (direction) {
                    SwipeToDismissBoxValue.EndToStart -> Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color.White, modifier = Modifier.padding(end = 24.dp))
                    SwipeToDismissBoxValue.StartToEnd -> Icon(Icons.Rounded.Share, contentDescription = "Share", tint = Color.White, modifier = Modifier.padding(start = 24.dp))
                    else -> {}
                }
            }
        },
        content = {
            VideoListItem(
                video = video, isFavorite = isFavorite, inSelectionMode = inSelectionMode, isSelected = isSelected,
                onClick = if (inSelectionMode) onSelectToggle else onClick,
                onLongPress = onLongPress, onFavoriteToggle = onFavoriteToggle
            )
        }
    )
}

// ═══════════════════════════════════════════════════════════════════════════════
// VIDEO LIST ITEM
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun VideoListItem(
    video: VideoItem,
    isFavorite: Boolean = false,
    inSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongPress: () -> Unit = {},
    onFavoriteToggle: () -> Unit = {}
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val appPreferences = remember(context) { AppPreferences(context) }
    val progressRev = appPreferences.lastProgressUpdate.longValue
    val progress = remember(video.uri, progressRev) { appPreferences.getVideoProgress(video.uri.toString()) }
    val cornerRadius = when (remember(progressRev) { appPreferences.getUiCornerStyle() }) {
        "SLEEK" -> 14.dp
        "EXTRA" -> 26.dp
        else -> 18.dp
    }
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnLongPress by rememberUpdatedState(onLongPress)
    val displayTitle = remember(video.title) { video.title.substringBeforeLast(".") }
    val formattedDuration = remember(video.duration) { formatTime(video.duration) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .then(if (c.isMatte) Modifier else Modifier.shadow(
                elevation = if (isSelected) 10.dp else 6.dp,
                shape = RoundedCornerShape(cornerRadius),
                ambientColor = if (isSelected) c.accentBlue.copy(0.35f) else c.cardShadowColor,
                spotColor = if (isSelected) c.accentBlue.copy(0.45f) else c.cardShadowColor
            ))
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                if (c.isMatte) {
                    SolidColor(if (isSelected) c.accentBlue.copy(alpha = 0.15f) else c.cardBg)
                } else {
                    if (isSelected) Brush.verticalGradient(listOf(c.accentBlue.copy(0.28f), c.cardBg))
                    else Brush.verticalGradient(listOf(c.cardBgElevated, c.cardBg))
                }
            )
            .border(
                width = if (isSelected) 1.8.dp else 1.3.dp,
                brush = if (c.isMatte) {
                    androidx.compose.ui.graphics.SolidColor(if (isSelected) c.accentBlue else c.glassBorder)
                } else {
                    if (isSelected) Brush.verticalGradient(listOf(Color.White.copy(0.65f), c.accentBlue))
                    else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))
                },
                shape = RoundedCornerShape(cornerRadius)
            )
            .pointerInput(Unit) {
                detectTapGestures(onTap = { latestOnClick() }, onLongPress = { latestOnLongPress() })
            }
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            // Selection checkbox
            AnimatedVisibility(visible = inSelectionMode) {
                Box(
                    modifier = Modifier.size(24.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) c.accentBlue else c.cardBg)
                        .border(1.5.dp, if (isSelected) Color.White else c.glassBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                }
                Spacer(Modifier.width(8.dp))
            }
            // Thumbnail with 3D bezel
            Box(
                modifier = Modifier
                    .width(116.dp)
                    .height(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF282A36))
                    .border(1.2.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            ) {
                AsyncImage(
                    model = remember(video.uri, video.duration) { buildVideoThumbnailRequest(context, video.uri, video.duration) },
                    contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                )
                // Duration text at bottom right of thumbnail (clean translucent pill badge, no text border)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 4.dp, end = 5.dp)
                        .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.5.dp)
                ) {
                    Text(
                        text = formattedDuration,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                if (progress > 0 && video.duration > 0) {
                    val r = (progress.toFloat() / video.duration).coerceIn(0f, 1f)
                    Box(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(0.5f))) {
                        Box(modifier = Modifier.fillMaxWidth(r).height(3.dp).background(c.accentBlue))
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(displayTitle, fontSize = 15.sp, color = c.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (!inSelectionMode) {
                IconButton(onClick = onFavoriteToggle) {
                    Icon(
                        if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = null, tint = if (isFavorite) Color(0xFFFF4D6D) else c.textSecondary
                    )
                }
            }
        }
    }
}

private data class HomeNavTab(
    val label: String,
    val icon: ImageVector
)

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

@Composable
internal fun HomeSwitchNavPill(
    currentTab: String,
    pagerState: androidx.compose.foundation.pager.PagerState,
    isProgrammaticScroll: Boolean = false,
    isCompactNarrow: Boolean = false,
    showMusicRedDot: Boolean = false,
    onPillSlideChanged: (Boolean, Float) -> Unit = { _, _ -> },
    onSelectTab: (String) -> Unit
) {
    val c = LocalAppColors.current
    val density = LocalDensity.current
    val view = LocalView.current
    val textMeasurer = rememberTextMeasurer()
    val coroutineScope = rememberCoroutineScope()
    val currentTabState by rememberUpdatedState(currentTab)

    val tabs = remember {
        listOf(
            HomeNavTab("MYCinema", Icons.Rounded.Theaters),
            HomeNavTab("Video", Icons.Rounded.Movie),
            HomeNavTab("Music", Icons.Rounded.MusicNote)
        )
    }

    val baseTextStyle = LocalTextStyle.current
    val labelStyle = remember(baseTextStyle, isCompactNarrow) {
        baseTextStyle.merge(
            TextStyle(
                fontSize = if (isCompactNarrow) 13.sp else 14.sp,
                fontWeight = FontWeight.Bold
            )
        )
    }
    val iconSize = if (isCompactNarrow) 18.dp else 19.dp
    val iconLabelGap = if (isCompactNarrow) 5.dp else 6.dp
    val collapsedWidth = if (isCompactNarrow) 44.dp else 48.dp
    val itemHeight = if (isCompactNarrow) 42.dp else 44.dp
    val gapDp = 4.dp
    val trackPadding = 5.dp
    val activeHorizontalPadding = if (isCompactNarrow) 13.dp else 16.dp

    val labelWidthsPx = remember(labelStyle, density.density, density.fontScale) {
        tabs.map { tab ->
            textMeasurer.measure(text = tab.label, style = labelStyle).size.width.toFloat()
        }
    }

    val collapsedWidthPx = with(density) { collapsedWidth.toPx() }
    val iconSizePx = with(density) { iconSize.toPx() }
    val iconLabelGapPx = with(density) { iconLabelGap.toPx() }
    val activeHorizontalPaddingPx = with(density) { activeHorizontalPadding.toPx() }
    val minExpandedWidthPx = with(density) { (if (isCompactNarrow) 96.dp else 104.dp).toPx() }
    val gapPx = with(density) { gapDp.toPx() }
    val trackPaddingPx = with(density) { trackPadding.toPx() }

    // Fixed uniform expanded width guarantees zero outer pill resizing / shadow re-rasterization across tabs.
    val uniformExpandedWidthPx = remember(labelWidthsPx, density.density, density.fontScale, isCompactNarrow) {
        val widestLabel = labelWidthsPx.maxOrNull() ?: 0f
        (activeHorizontalPaddingPx * 2f + iconSizePx + iconLabelGapPx + widestLabel)
            .coerceAtLeast(minExpandedWidthPx)
    }
    val totalTrackWidthPx = remember(uniformExpandedWidthPx, collapsedWidthPx, gapPx) {
        uniformExpandedWidthPx + collapsedWidthPx * (tabs.size - 1) + gapPx * (tabs.size - 1)
    }
    val totalTrackWidthDp = remember(totalTrackWidthPx, density.density) {
        with(density) { totalTrackWidthPx.toDp() }
    }

    val initialSelectedIndex = remember { tabs.indexOfFirst { it.label == currentTab }.coerceAtLeast(0) }
    val selectedIndex = remember(currentTab) {
        tabs.indexOfFirst { it.label == currentTab }.coerceAtLeast(0)
    }

    // Per-tab focus Animatables eliminate the 1-frame snap before LaunchedEffect runs and handle rapid reversals smoothly.
    val focusAnimatables = remember {
        List(tabs.size) { index -> Animatable(if (index == initialSelectedIndex) 1f else 0f) }
    }
    var isDraggingPill by remember { mutableStateOf(false) }

    val pagerProgress by remember {
        derivedStateOf {
            (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                .coerceIn(0f, (tabs.size - 1).toFloat())
        }
    }
    val isManualPagerSwiping = !isDraggingPill && !isProgrammaticScroll && pagerState.isScrollInProgress

    // Sync pill 1:1 while the user manually swipes the HorizontalPager body.
    LaunchedEffect(isManualPagerSwiping) {
        if (!isManualPagerSwiping) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { pagerProgress }
            .collect { progress ->
                tabs.indices.forEach { i ->
                    val w = (1f - kotlin.math.abs(progress - i)).coerceIn(0f, 1f)
                    focusAnimatables[i].snapTo(w)
                }
            }
    }

    // Smoothly settle focus weights on tab selection or after releasing a pill slide.
    LaunchedEffect(selectedIndex, isDraggingPill, isManualPagerSwiping) {
        if (isDraggingPill || isManualPagerSwiping) return@LaunchedEffect
        // If a manual page swipe just finished, avoid snapping backward before settled currentTab updates.
        if (!isProgrammaticScroll && pagerState.currentPage != selectedIndex) return@LaunchedEffect
        kotlinx.coroutines.coroutineScope {
            tabs.indices.forEach { i ->
                val target = if (i == selectedIndex) 1f else 0f
                if (kotlin.math.abs(focusAnimatables[i].value - target) > 0.001f) {
                    launch {
                        focusAnimatables[i].animateTo(
                            targetValue = target,
                            animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing)
                        )
                    }
                }
            }
        }
    }

    val normalizedFocus = List(tabs.size) { index ->
        focusAnimatables[index].value.coerceIn(0f, 1f)
    }

    val activeIndicatorColor = c.accentBlue.copy(alpha = 1f)

    val isBrightAccent = remember(activeIndicatorColor) {
        (0.299f * activeIndicatorColor.red + 0.587f * activeIndicatorColor.green + 0.114f * activeIndicatorColor.blue) > 0.65f ||
            activeIndicatorColor == Color.White || activeIndicatorColor == Color(0xFFFFFFFF) || activeIndicatorColor == Color(0xFFF8FAFC)
    }

    val tabWidthsPx = normalizedFocus.map { focus ->
        lerpFloat(collapsedWidthPx, uniformExpandedWidthPx, focus)
    }
    val tabStartsPx = buildList {
        var offset = 0f
        tabWidthsPx.forEachIndexed { index, width ->
            add(offset)
            offset += width + if (index < tabWidthsPx.lastIndex) gapPx else 0f
        }
    }

    val currentTabStarts by rememberUpdatedState(tabStartsPx)
    val currentTabWidths by rememberUpdatedState(tabWidthsPx)
    val latestSelectedIndex by rememberUpdatedState(selectedIndex)
    val latestOnPillSlideChanged by rememberUpdatedState(onPillSlideChanged)
    val latestOnSelectTab by rememberUpdatedState(onSelectTab)

    val maxIndicatorLeftPx = (totalTrackWidthPx - uniformExpandedWidthPx).coerceAtLeast(0f)
    val indicatorLeftPx = tabStartsPx.indices.sumOf { i ->
        (tabStartsPx[i] * normalizedFocus[i]).toDouble()
    }.toFloat().coerceIn(0f, maxIndicatorLeftPx)
    val indicatorWidthPx = uniformExpandedWidthPx.coerceAtLeast(collapsedWidthPx)

    val containerBg = remember(c) {
        if (c.isMatte) {
            SolidColor(c.cardBgElevated.copy(alpha = 1f))
        } else if (c.isDark) {
            Brush.verticalGradient(
                listOf(
                    Color(0xFF1A1D25),
                    Color(0xFF111319)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White,
                    Color(0xFFF1F5F9)
                )
            )
        }
    }

    val containerBorder = remember(c) {
        if (c.isDark) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.16f),
                    Color.White.copy(alpha = 0.05f)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White,
                    c.glassBorder
                )
            )
        }
    }

    Box(
        modifier = Modifier
            .testTag("home_nav_pill")
            .width(totalTrackWidthDp + trackPadding * 2)
            .then(
                if (c.isMatte) {
                    Modifier.shadow(10.dp, CircleShape, ambientColor = c.cardShadowColor, spotColor = c.cardShadowColor)
                } else {
                    Modifier.shadow(
                        elevation = 18.dp,
                        shape = CircleShape,
                        ambientColor = if (c.isDark) Color.Black.copy(alpha = 0.58f) else c.cardShadowColor,
                        spotColor = if (c.isDark) Color.Black.copy(alpha = 0.48f) else c.cardShadowColor
                    )
                }
            )
            .clip(CircleShape)
            .background(containerBg)
            .border(0.9.dp, containerBorder, CircleShape)
            .pointerInput(tabs.size, collapsedWidthPx, gapPx, trackPaddingPx) {
                val touchSlopPx = viewConfiguration.touchSlop
                val slotStepPx = (collapsedWidthPx + gapPx).coerceAtLeast(1f)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startX = down.position.x
                    val downLocalX = startX - trackPaddingPx
                    val startsSnapshot = currentTabStarts
                    val widthsSnapshot = currentTabWidths
                    val downSlot = startsSnapshot.indices.minByOrNull { idx ->
                        val start = startsSnapshot[idx]
                        val end = start + widthsSnapshot[idx]
                        when {
                            downLocalX < start -> start - downLocalX
                            downLocalX > end -> downLocalX - end
                            else -> 0f
                        }
                    } ?: latestSelectedIndex
                    val currentVisualProgress = focusAnimatables.indices
                        .sumOf { (it * focusAnimatables[it].value).toDouble() }
                        .toFloat()
                        .coerceIn(0f, (tabs.size - 1).toFloat())
                    val dragBaseProgress = if (downSlot == latestSelectedIndex) currentVisualProgress else downSlot.toFloat()

                    var isSliding = false
                    var latestProgress = currentVisualProgress
                    var lastHapticSlot = kotlin.math.round(currentVisualProgress).toInt().coerceIn(0, tabs.lastIndex)

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                if (isSliding) change?.consume()
                                break
                            }
                            val currentX = change.position.x
                            val dx = currentX - startX
                            if (!isSliding && kotlin.math.abs(dx) > touchSlopPx) {
                                isSliding = true
                                isDraggingPill = true
                            }
                            if (isSliding) {
                                change.consume()
                                val nextProgress = (dragBaseProgress + dx / slotStepPx)
                                    .coerceIn(0f, (tabs.size - 1).toFloat())
                                latestProgress = nextProgress
                                val crossedSlot = kotlin.math.round(nextProgress).toInt().coerceIn(0, tabs.lastIndex)
                                if (crossedSlot != lastHapticSlot) {
                                    lastHapticSlot = crossedSlot
                                    view.performHaptic(HapticType.TICK)
                                }
                                latestOnPillSlideChanged(true, nextProgress)
                                coroutineScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                    tabs.indices.forEach { i ->
                                        val w = (1f - kotlin.math.abs(nextProgress - i)).coerceIn(0f, 1f)
                                        focusAnimatables[i].snapTo(w)
                                    }
                                }
                            }
                        }
                    } finally {
                        if (isSliding) {
                            val finalIdx = kotlin.math.round(latestProgress).toInt().coerceIn(0, tabs.lastIndex)
                            val finalTab = tabs[finalIdx].label
                            isDraggingPill = false
                            latestOnPillSlideChanged(false, finalIdx.toFloat())
                            latestOnSelectTab(finalTab)
                        }
                    }
                }
            }
    ) {
        Box(
            modifier = Modifier
                .padding(trackPadding)
        ) {
            Box(
                modifier = Modifier
                    .width(with(density) { indicatorWidthPx.toDp() })
                    .height(itemHeight)
                    .graphicsLayer { translationX = indicatorLeftPx }
                    .then(
                        if (c.isMatte) {
                            Modifier
                        } else {
                            Modifier.shadow(
                                elevation = if (c.isDark) 8.dp else 6.dp,
                                shape = CircleShape,
                                ambientColor = activeIndicatorColor.copy(alpha = 0.45f),
                                spotColor = activeIndicatorColor.copy(alpha = 0.45f)
                            )
                        }
                    )
                    .clip(CircleShape)
                    .background(activeIndicatorColor)
                    .border(
                        0.8.dp,
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.28f),
                                Color.White.copy(alpha = 0.04f)
                            )
                        ),
                        CircleShape
                    )
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(gapDp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val selectedContentColor = if (isBrightAccent) Color(0xFF0F172A) else Color.White
                val unselectedIconColor = if (c.isDark) Color.White.copy(alpha = 0.85f) else c.textSecondary

                tabs.forEachIndexed { index, tab ->
                    val focus = normalizedFocus[index]
                    val itemTint = androidx.compose.ui.graphics.lerp(unselectedIconColor, selectedContentColor, focus)
                    val labelAlpha = ((focus - 0.18f) / 0.82f).coerceIn(0f, 1f)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .width(with(density) { tabWidthsPx[index].toDp() })
                            .height(itemHeight)
                            .clip(CircleShape)
                            .holdActionHint(enabled = !isDraggingPill) {
                                val action = when (tab.label) {
                                    "MYCinema" -> "Explore Movies & Shows"
                                    "Video" -> "Browse Device Video Library"
                                    "Music" -> if (showMusicRedDot) "NEW: Stream Online Music (JioSaavn & YT Music)" else "Open Music Player & Charts"
                                    else -> tab.label
                                }
                                if (currentTabState == tab.label) "$action (Current)" else "Switch to ${tab.label}: $action"
                            }
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null
                            ) {
                                onSelectTab(tab.label)
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = itemTint,
                                modifier = Modifier
                                    .size(iconSize)
                                    .graphicsLayer {
                                        val s = 1f + 0.12f * focus
                                        scaleX = s
                                        scaleY = s
                                    }
                            )
                            if (tab.label == "Music" && showMusicRedDot) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 3.dp, y = (-2).dp)
                                        .size(7.5.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFF2D55))
                                        .border(1.dp, if (c.isDark) Color(0xFF14161D) else Color.White, CircleShape)
                                )
                            }
                        }
                        if (focus > 0.01f) {
                            Spacer(Modifier.width(iconLabelGap * focus))
                            Box(
                                modifier = Modifier
                                    .width(with(density) { (labelWidthsPx[index] * focus).toDp() })
                                    .clipToBounds(),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = tab.label,
                                    color = selectedContentColor.copy(alpha = labelAlpha),
                                    style = labelStyle,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.wrapContentWidth(align = Alignment.Start, unbounded = true)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingMusicMiniPlayer(
    onOpenMusic: () -> Unit
) {
    val view = androidx.compose.ui.platform.LocalView.current
    val adaptive = rememberAdaptiveLayout()
    val isMusicPlaying by remember { MusicService.isMusicPlaying }
    val nowPlayingTitle by remember { MusicService.nowPlayingTitle }
    val nowPlayingArtist by remember { MusicService.nowPlayingArtist }
    val nowPlayingArtUri by remember { MusicService.nowPlayingArtUri }
    val isMiniPlayerDismissed by remember { MusicService.isMiniPlayerDismissed }

    AnimatedVisibility(
        visible = !isMiniPlayerDismissed && (isMusicPlaying || nowPlayingTitle.isNotBlank()),
        enter = fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
            slideInVertically(
                initialOffsetY = { it / 3 },
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f)
            ),
        exit = fadeOut(animationSpec = tween(160, easing = FastOutSlowInEasing)) +
            slideOutVertically(
                targetOffsetY = { it / 3 },
                animationSpec = tween(180, easing = FastOutSlowInEasing)
            ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = adaptive.horizontalGutter)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.widthIn(max = adaptive.miniPlayerMaxWidth).fillMaxWidth()) {
                MusicMiniPlayerPill(
                    title = nowPlayingTitle,
                    artist = nowPlayingArtist,
                    artUri = nowPlayingArtUri,
                    isPlaying = isMusicPlaying,
                    onPlayPause = { MusicService.togglePlayPause() },
                    onNext = { MusicService.playNext() },
                    onPrev = { MusicService.playPrevious() },
                    onClose = {
                        MusicService.stopAndDismiss()
                    },
                    onClick = {
                        onOpenMusic()
                    }
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// HELPER COMPOSABLES
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun VideoInfoRow(
    label: String,
    value: String,
    c: com.example.ymediaplayer.theme.AppColors,
    onCopy: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 12.sp, color = c.textSecondary)
            Text(value, fontSize = 14.sp, color = c.textPrimary, fontWeight = FontWeight.Medium)
        }
        if (onCopy != null) {
            IconButton(onClick = onCopy, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Rounded.ContentCopy,
                    contentDescription = "Copy $label",
                    tint = c.accentBlue,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
    HorizontalDivider(color = c.glassBorder, modifier = Modifier.padding(top = 6.dp))
}

// ═══════════════════════════════════════════════════════════════════════════════
// THEME DIALOG
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
private fun ThemeSelectionDialog(
    currentTheme: com.example.ymediaplayer.ui.PlayerTheme,
    onSelectTheme: (com.example.ymediaplayer.ui.PlayerTheme) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(if (!c.isDark) Color.White else c.dropdownBg)
                .border(1.dp, if (!c.isDark) Color(0xFFE2E8F0) else c.glassBorder, RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("App Color Theme", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.textSecondary)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Select an accent color theme for the app:", fontSize = 12.sp, color = c.textSecondary)
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                com.example.ymediaplayer.ui.PlayerTheme.entries.forEach { theme ->
                    val isSelected = currentTheme == theme
                    val themeAccentColor = if (!c.isDark) {
                        when (theme) {
                            com.example.ymediaplayer.ui.PlayerTheme.WHITE -> Color(0xFF0F172A)
                            com.example.ymediaplayer.ui.PlayerTheme.YELLOW -> Color(0xFFD97706)
                            else -> theme.primaryAccent
                        }
                    } else theme.primaryAccent

                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(if (isSelected) themeAccentColor.copy(alpha = if (!c.isDark) 0.10f else 0.18f) else (if (!c.isDark) Color(0xFFF8FAFC) else c.glassBgNested))
                            .border(if (isSelected) 1.5.dp else 0.8.dp, if (isSelected) themeAccentColor else (if (!c.isDark) Color(0xFFE2E8F0) else c.glassBorder), RoundedCornerShape(16.dp))
                            .clickable { onSelectTheme(theme); onDismiss() }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(theme.previewGradient))
                                .border(1.2.dp, if (!c.isDark) Color(0xFFCBD5E1) else Color.White.copy(0.4f), CircleShape)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                theme.displayName,
                                fontSize = 15.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (isSelected) themeAccentColor else c.textPrimary
                            )
                            Text(theme.description, fontSize = 11.sp, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (isSelected) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = themeAccentColor, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}
