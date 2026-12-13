package com.example.ymediaplayer.ui

import android.app.Activity
import com.example.ymediaplayer.MainActivity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.ymediaplayer.data.*
import com.example.ymediaplayer.service.MusicService
import com.example.ymediaplayer.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderDetailScreen(
    folderId: String,
    folderName: String,
    onBack: () -> Unit,
    onVideoClick: (String) -> Unit
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val adaptive = rememberAdaptiveLayout()
    val repository = remember { VideoRepository(context) }
    val appPreferences = remember { AppPreferences(context) }
    val fileManager = remember { FileManager(context) }
    val coroutineScope = rememberCoroutineScope()
    val libraryFeedback = remember { SnackbarHostState() }
    val homeSection = VideoHomeSection.fromFolderId(folderId)

    val cachedInitialFolder = remember { repository.getCachedFolderByIdSync(folderId) }
    var folder by remember { mutableStateOf(cachedInitialFolder) }
    var isLoading by remember { mutableStateOf(folder == null) }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    // Media View Type & Sorting
    var currentViewType by remember { mutableStateOf(appPreferences.getMediaViewType()) }
    var sortOrder by remember {
        mutableStateOf(runCatching { SortOrder.valueOf(appPreferences.getSortOrder()) }.getOrDefault(SortOrder.DATE))
    }
    var showSortMenu by remember { mutableStateOf(false) }

    // Hoisted scroll states so search toggles or video playback resume preserve scroll position
    val detailListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val detailGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val detailSearchListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val detailSearchGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()

    // Search state
    var isSearching by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }

    // Multi-select state
    var selectedVideoIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val inSelectionMode = selectedVideoIds.isNotEmpty()

    // Context & Dialog states
    var videoActionTarget by remember { mutableStateOf<VideoItem?>(null) }
    var renameVideoTarget by remember { mutableStateOf<VideoItem?>(null) }
    var deleteVideosConfirm by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var videoInfoTarget by remember { mutableStateOf<VideoItem?>(null) }
    var videoInfoData by remember { mutableStateOf<VideoInfo?>(null) }
    var favorites by remember { mutableStateOf(appPreferences.getFavorites()) }

    val toggleFavorite: (String) -> Unit = { uri ->
        val becomingFavorite = !favorites.contains(uri)
        appPreferences.toggleFavorite(uri)
        favorites = appPreferences.getFavorites()
        if (becomingFavorite) {
            AppHeartFeedback.trigger()
        }
    }

    // Android 11+ Recycle Bin Permission Launcher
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

    // Watch MediaStore and Download/Movies directories for live downloading updates
    DisposableEffect(folderId) {
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        var lastObserverRefreshMs = 0L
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
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            runCatching {
                context.contentResolver.registerContentObserver(
                    android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    true,
                    observer
                )
            }
        }
        val watcher = if (folderId == "recently_added" || folderId == "all_videos") {
            com.example.ymediaplayer.data.DownloadDirectoryWatcher {
                VideoRepository.invalidateCache()
                refreshTrigger++
            }.apply { start() }
        } else null
        onDispose {
            context.contentResolver.unregisterContentObserver(observer)
            watcher?.stop()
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
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val progressVersion = appPreferences.lastProgressUpdate.longValue

    // Load folder content
    LaunchedEffect(folderId, refreshTrigger, progressVersion) {
        if (folder == null) {
            isLoading = true
        }
        val allFolders = repository.getFoldersWithVideos()
        val loadedFolder = withContext(Dispatchers.Default) {
            if (folderId == "all_videos") {
                val allVideos = allFolders.flatMap { it.videos }.distinctBy { it.uri.toString() }
                VideoFolder(id = "all_videos", name = "All Videos", videos = allVideos)
            } else if (folderId == "favorites") {
                val favSet = appPreferences.getFavorites()
                val favVideos = allFolders.flatMap { it.videos }
                    .distinctBy { it.uri.toString() }
                    .filter { favSet.contains(it.uri.toString()) }
                VideoFolder(id = "favorites", name = "Favorites", videos = favVideos)
            } else if (folderId == "recently_added") {
                val excludeSec = appPreferences.getExcludeShortClipsSeconds()
                val hidden = appPreferences.getHiddenHomeVideos(VideoHomeSection.RECENTLY_ADDED)
                val recentVideos = allFolders.flatMap { it.videos }
                    .distinctBy { it.uri.toString() }
                    .filter { it.uri.toString() !in hidden && (it.isDownloading || excludeSec == 0 || it.duration >= excludeSec * 1000L) }
                    .sortedWith(compareByDescending<VideoItem> { it.dateAdded }.thenByDescending { it.id })
                VideoFolder(id = "recently_added", name = "Recently Added", videos = recentVideos)
            } else if (folderId == "continue_watching") {
                val playedUris = appPreferences.getPlayedUris()
                val playedOrder = playedUris.mapIndexed { index, uri -> uri to index }.toMap()
                val allVideos = allFolders.flatMap { it.videos }.distinctBy { it.uri.toString() }
                val allKnownVideos = allVideos.toMutableList()
                val existingUris = allVideos.map { it.uri.toString() }.toSet()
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
                val cwVideos = allKnownVideos.filter { video ->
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
                )
                VideoFolder(id = "continue_watching", name = "Continue Watching", videos = cwVideos)
            } else if (folderId == "last_played") {
                val playedUris = appPreferences.getPlayedUris()
                val allVideosMap = allFolders.flatMap { it.videos }.distinctBy { it.uri.toString() }.associateBy { it.uri.toString() }
                val playedVideos = playedUris.mapNotNull { allVideosMap[it] }
                VideoFolder(id = "last_played", name = "Last Played", videos = playedVideos)
            } else {
                allFolders.find { it.id == folderId }
            }
        }
        folder = loadedFolder
        isLoading = false
    }

    LaunchedEffect(isSearching) {
        if (isSearching) searchFocusRequester.requestFocus()
    }

    // Back handling: clear selection or search; normal back delegates to NavDisplay predictive slide
    BackHandler(enabled = inSelectionMode || isSearching) {
        when {
            inSelectionMode -> selectedVideoIds = emptySet()
            isSearching -> {
                isSearching = false
                searchQuery = ""
            }
        }
    }

    // Processed and sorted videos
    val rawVideos = folder?.videos ?: emptyList()
    val displayVideos = remember(rawVideos, searchQuery, sortOrder) {
        val filtered = if (searchQuery.isNotBlank()) {
            rawVideos.filter { it.title.contains(searchQuery, ignoreCase = true) }
        } else {
            rawVideos
        }
        if ((folderId == "continue_watching" || folderId == "recently_added" || folderId == "last_played") && sortOrder == SortOrder.DATE) {
            filtered
        } else {
            filtered.sortVideosWithOrder(sortOrder)
        }
    }

    val totalFolderSize = remember(rawVideos) { rawVideos.sumOf { it.size } }

    Box(modifier = Modifier.fillMaxSize()) {
        // Dynamic Ambient Background (Draw-phase only to prevent 60fps recomposition)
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
                        glowStrength = glowStrength * 0.75f,
                        glowSpread = glowSpread,
                        glowSaturation = glowSaturation,
                        secondaryCenterXFraction = 0.88f,
                        secondaryCenterYFraction = 0.75f
                    )
                }
        )

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(libraryFeedback) },
            topBar = {
                if (inSelectionMode) {
                    // Multi-Select Top Bar
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (c.isMatte) c.baseBackground else c.topBarScrim)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { selectedVideoIds = emptySet() },
                                modifier = Modifier.holdActionHint { "Clear selection" }
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = c.textPrimary)
                            }
                            Text(
                                "${selectedVideoIds.size} selected",
                                color = c.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    selectedVideoIds = displayVideos.map { it.id }.toSet()
                                },
                                modifier = Modifier.holdActionHint { "Select all videos in folder" }
                            ) {
                                Text("Select All", color = c.accentBlue, fontWeight = FontWeight.SemiBold)
                            }
                            IconButton(
                                onClick = {
                                    val uris = displayVideos.filter { selectedVideoIds.contains(it.id) }.map { it.uri }
                                    val intent = fileManager.buildShareMultipleIntent(uris)
                                    try {
                                        context.startActivity(Intent.createChooser(intent, "Share videos"))
                                    } catch (_: Exception) {
                                        AppToast.show(context, "No app found to share")
                                    }
                                    selectedVideoIds = emptySet()
                                },
                                modifier = Modifier.holdActionHint { "Share ${selectedVideoIds.size} selected videos" }
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share", tint = c.textPrimary)
                            }
                            IconButton(
                                onClick = {
                                    val items = displayVideos.filter { selectedVideoIds.contains(it.id) }
                                    requestVideoDeletion(items)
                                },
                                modifier = Modifier.holdActionHint { "Delete ${selectedVideoIds.size} selected videos" }
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color(0xFFE53935))
                            }
                        }
                    }
                } else {
                    // Standard Top Bar
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (c.isMatte) c.baseBackground else c.topBarScrim),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier
                                .widthIn(max = adaptive.contentMaxWidth)
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = adaptive.horizontalGutter, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Back Button
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .size(38.dp)
                                    .holdActionHint { "Back to folders" }
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = c.textPrimary, modifier = Modifier.size(22.dp))
                            }

                            Spacer(Modifier.width(12.dp))

                            if (isSearching) {
                                // Live In-Folder Search Input
                                val searchCorner = when (appPreferences.getUiCornerStyle()) {
                                    "SLEEK" -> 16.dp
                                    "EXTRA" -> 28.dp
                                    else -> 22.dp
                                }
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .then(
                                            if (c.isMatte) Modifier
                                            else Modifier.shadow(
                                                elevation = 8.dp,
                                                shape = RoundedCornerShape(searchCorner),
                                                ambientColor = if (c.isDark) Color.Black.copy(alpha = 0.55f) else c.cardShadowColor,
                                                spotColor = if (c.isDark) Color.Black.copy(alpha = 0.45f) else c.cardShadowColor
                                            )
                                        )
                                        .clip(RoundedCornerShape(searchCorner))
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
                                            if (c.isMatte) androidx.compose.ui.graphics.SolidColor(c.glassBorder)
                                            else if (searchQuery.isNotBlank()) Brush.verticalGradient(listOf(c.accentBlue, c.cardBorderHighlight, c.accentBlue.copy(alpha = 0.4f)))
                                            else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow)),
                                            RoundedCornerShape(searchCorner)
                                        )
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = c.accentBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                        if (searchQuery.isEmpty()) {
                                            Text("Search in folder...", color = c.textHint, fontSize = 14.sp)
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
                                        IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(24.dp)) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = c.textSecondary, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                                Spacer(Modifier.width(6.dp))
                                IconButton(onClick = { isSearching = false; searchQuery = "" }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Close search", tint = c.textPrimary, modifier = Modifier.size(20.dp))
                                }
                            } else {
                                // Folder Title & Subtitle
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        folderName,
                                        fontSize = if (adaptive.isCompactNarrow) 18.sp else 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = c.textPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        if (folderId == "continue_watching") "${rawVideos.size} in progress · Tap to resume"
                                        else "${rawVideos.size} videos · ${formatSize(totalFolderSize)}",
                                        fontSize = 11.5.sp,
                                        color = c.textSecondary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(if (adaptive.isCompactNarrow) 2.dp else 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val actionBtnSize = if (adaptive.isCompactNarrow) 34.dp else 38.dp
                                    // Search Icon
                                    IconButton(
                                        onClick = { isSearching = true },
                                        modifier = Modifier
                                            .size(actionBtnSize)
                                            .holdActionHint { "Search videos in $folderName" }
                                    ) {
                                        Icon(Icons.Filled.Search, contentDescription = "Search", tint = c.textPrimary, modifier = Modifier.size(21.dp))
                                    }

                                    // Media View Switcher Button & Dropdown
                                    MediaViewSwitcherMenu(
                                        currentViewType = currentViewType,
                                        onViewTypeSelected = { newType ->
                                            currentViewType = newType
                                            appPreferences.saveMediaViewType(newType)
                                        }
                                    )

                                    // Sort Menu Button & Dropdown
                                    Box {
                                        IconButton(
                                            onClick = { showSortMenu = true },
                                            modifier = Modifier
                                                .size(actionBtnSize)
                                                .holdActionHint { "Sort videos (${sortOrder.displayName})" }
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort", tint = c.textPrimary, modifier = Modifier.size(21.dp))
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
                    }
                }
            }
        ) { paddingValues ->
            if (isLoading && folder == null) {
                Box(modifier = Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.accentBlue, strokeWidth = 3.dp)
                }
            } else if (displayVideos.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .padding(32.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(c.glassBg)
                            .border(1.2.dp, c.glassBorder, RoundedCornerShape(24.dp))
                            .padding(horizontal = 36.dp, vertical = 28.dp)
                    ) {
                        Icon(
                            if (folderId == "continue_watching") Icons.Rounded.PlayCircle else Icons.Rounded.VideoLibrary,
                            contentDescription = null,
                            tint = c.textSecondary,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            if (searchQuery.isNotEmpty()) "No Matching Videos"
                            else if (folderId == "continue_watching") "No Videos in Continue Watching"
                            else "Folder is Empty",
                            color = c.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (searchQuery.isNotEmpty()) "Try a different search keyword"
                            else if (folderId == "continue_watching") "Videos you start watching will appear here"
                            else if (folderId == "favorites") "No favorite videos yet. Tap the heart icon in video player to add favorites"
                            else "No videos found in this folder",
                            color = c.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = paddingValues.calculateTopPadding()),
                    contentAlignment = Alignment.TopCenter
                ) {
                    AnimatedContent(
                        targetState = currentViewType,
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                             scaleIn(initialScale = 0.97f, animationSpec = tween(220, easing = FastOutSlowInEasing)))
                            .togetherWith(
                                fadeOut(animationSpec = tween(160)) +
                                scaleOut(targetScale = 1.02f, animationSpec = tween(160))
                            )
                        },
                        label = "ViewTypeTransition",
                        modifier = Modifier
                            .widthIn(max = adaptive.contentMaxWidth)
                            .fillMaxSize()
                    ) { vt ->
                        MediaFilesView(
                            videos = displayVideos,
                            viewType = vt,
                            inSelectionMode = inSelectionMode,
                            selectedVideoIds = selectedVideoIds,
                            favorites = favorites,
                            listState = if (searchQuery.isNotBlank()) detailSearchListState else detailListState,
                            gridState = if (searchQuery.isNotBlank()) detailSearchGridState else detailGridState,
                            onVideoClick = { video ->
                                com.example.ymediaplayer.player.VideoPlaybackManager.activePlaylistQueue = displayVideos
                                onVideoClick(video.uri.toString())
                            },
                            onVideoLongPress = { video ->
                                view.performHaptic(HapticType.MEDIUM)
                                if (!inSelectionMode) {
                                    videoActionTarget = video
                                } else {
                                    selectedVideoIds = if (selectedVideoIds.contains(video.id)) {
                                        selectedVideoIds - video.id
                                    } else {
                                        selectedVideoIds + video.id
                                    }
                                }
                            },
                            onFavoriteToggle = { video -> toggleFavorite(video.uri.toString()) },
                            onSelectToggle = { video ->
                                selectedVideoIds = if (selectedVideoIds.contains(video.id)) {
                                    selectedVideoIds - video.id
                                } else {
                                    selectedVideoIds + video.id
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                            headerContent = {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = adaptive.horizontalGutter, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${displayVideos.size} VIDEOS",
                                        color = c.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "View: ${vt.displayName}",
                                        color = if (!c.isDark) Color(0xFF64748B) else c.accentBlue,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            },
                            contentPadding = PaddingValues(bottom = 120.dp)
                        )
                    }
                }
            }
        }

        // Floating Music Mini Bar at bottom of FolderDetailScreen (Video Section)
        val isMiniPlayerDismissed by remember { MusicService.isMiniPlayerDismissed }
        val isMusicPlaying by remember { MusicService.isMusicPlaying }
        val nowPlayingTitle by remember { MusicService.nowPlayingTitle }
        val nowPlayingArtist by remember { MusicService.nowPlayingArtist }
        val nowPlayingArtUri by remember { MusicService.nowPlayingArtUri }

        AnimatedVisibility(
            visible = !isMiniPlayerDismissed && (isMusicPlaying || nowPlayingTitle.isNotBlank()),
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp, start = adaptive.horizontalGutter, end = adaptive.horizontalGutter)
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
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
                            view.performHaptic(HapticType.LIGHT)
                            MusicService.stopAndDismiss()
                        },
                        onClick = {
                            view.performHaptic(HapticType.LIGHT)
                            MainActivity.openMusicTrigger.value = true
                        }
                    )
                }
            }
        }

        // ═══════════════════════════════════════════════════════════════════════
        // BOTTOM SHEETS & DIALOGS
        // ═══════════════════════════════════════════════════════════════════════

        // Video Context Bottom Sheet
        videoActionTarget?.let { video ->
            ExpandableModalBottomSheet(
                onDismissRequest = { videoActionTarget = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = c.cardBgElevated,
                cornerRadius = 28.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
                    // Header with thumbnail and title
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF282A36))
                                .border(1.dp, Color.White.copy(0.25f), RoundedCornerShape(10.dp))
                        ) {
                            coil3.compose.AsyncImage(
                                model = remember(video.uri, video.duration) {
                                    buildVideoThumbnailRequest(context, video.uri, video.duration)
                                },
                                contentDescription = null,
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                video.title.substringBeforeLast("."),
                                color = c.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(formatSize(video.size), color = c.textSecondary, fontSize = 12.sp)
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = c.glassBorder)
                    Spacer(Modifier.height(8.dp))

                    // Action Items
                    VideoActionItem(Icons.Rounded.PlayArrow, "Play", c.accentBlue) {
                        com.example.ymediaplayer.player.VideoPlaybackManager.activePlaylistQueue = displayVideos
                        onVideoClick(video.uri.toString())
                        videoActionTarget = null
                    }
                    VideoActionItem(
                        if (favorites.contains(video.uri.toString())) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        if (favorites.contains(video.uri.toString())) "Remove from Favorites" else "Add to Favorites",
                        if (favorites.contains(video.uri.toString())) Color(0xFFFF4D6D) else c.textPrimary
                    ) {
                        toggleFavorite(video.uri.toString())
                        videoActionTarget = null
                    }
                    VideoActionItem(Icons.Rounded.DriveFileRenameOutline, "Rename", c.textPrimary) {
                        renameVideoTarget = video
                        videoActionTarget = null
                    }
                    VideoActionItem(Icons.Rounded.Share, "Share", c.textPrimary) {
                        val intent = fileManager.buildShareIntent(video.uri)
                        try {
                            context.startActivity(Intent.createChooser(intent, "Share video"))
                        } catch (_: Exception) {
                            AppToast.show(context, "No app found to share")
                        }
                        videoActionTarget = null
                    }
                    VideoActionItem(Icons.Rounded.Info, "Video Info", c.textPrimary) {
                        videoInfoTarget = video
                        videoActionTarget = null
                    }
                    homeSection?.let { section ->
                        VideoActionItem(Icons.Rounded.PlaylistRemove, "Remove from this list", c.textPrimary) {
                            val uri = video.uri.toString()
                            appPreferences.hideHomeVideo(section, uri)
                            videoActionTarget = null
                            coroutineScope.launch {
                                if (libraryFeedback.showImmediate("Removed from ${section.title}", "Undo", duration = SnackbarDuration.Short)
                                    == SnackbarResult.ActionPerformed) appPreferences.restoreHomeVideo(section, uri)
                            }
                        }
                    }
                    if (appPreferences.getVideoProgress(video.uri.toString()) > 0) {
                        VideoActionItem(Icons.Rounded.History, "Clear Watch Progress", c.textSecondary) {
                            appPreferences.clearVideoProgress(video.uri.toString())
                            refreshTrigger++
                            videoActionTarget = null
                        }
                    }
                    VideoActionItem(Icons.Rounded.CheckBox, "Select", c.textPrimary) {
                        selectedVideoIds = selectedVideoIds + video.id
                        videoActionTarget = null
                    }
                    VideoActionItem(Icons.Rounded.Delete, if (hasRecycleBin) "Move to Recycle Bin" else "Delete video", Color(0xFFE53935)) {
                        requestVideoDeletion(listOf(video))
                        videoActionTarget = null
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
                containerColor = c.dropdownBg,
                title = { Text("Rename Video", color = c.textPrimary, fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("New file name", color = c.textSecondary) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = c.accentBlue,
                            unfocusedBorderColor = c.glassBorder,
                            focusedTextColor = c.textPrimary,
                            unfocusedTextColor = c.textPrimary,
                            cursorColor = c.accentBlue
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
                    }) {
                        Text("Rename", color = c.accentBlue, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { renameVideoTarget = null }) {
                        Text("Cancel", color = c.textSecondary)
                    }
                }
            )
        }

        // Delete Confirm Dialog (Recycle Bin)
        if (deleteVideosConfirm.isNotEmpty()) {
            val count = deleteVideosConfirm.size
            val hasRecycleBin = FileManager.supportsRecycleBin(deleteVideosConfirm.map { it.uri })
            AlertDialog(
                onDismissRequest = { deleteVideosConfirm = emptyList() },
                containerColor = c.dropdownBg,
                title = {
                    Text(
                        if (!hasRecycleBin) "Permanently delete $count video(s)?" else if (count == 1) "Move to Recycle Bin?" else "Move $count Videos to Bin?",
                        color = c.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        if (hasRecycleBin) "Videos will be moved to your device's Recycle Bin where they can be restored for a limited time." else "These videos will be permanently deleted and cannot be restored. Some files or Android versions do not support the system Recycle Bin.",
                        color = c.textSecondary,
                        fontSize = 14.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val uris = deleteVideosConfirm.map { it.uri }
                        deleteVideosConfirm = emptyList()
                        coroutineScope.launch {
                            pendingDeletedUris = uris
                            val result = fileManager.deleteVideos(uris)
                            handleFileOperation(result)
                        }
                    }) {
                        Text(if (hasRecycleBin) "Move to Bin" else "Delete permanently", color = Color(0xFFE53935), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deleteVideosConfirm = emptyList() }) {
                        Text("Cancel", color = c.textSecondary)
                    }
                }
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
                    containerColor = c.dropdownBg,
                    cornerRadius = 28.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 32.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Video Information", color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            IconButton(
                                onClick = {
                                    val allDetails = buildString {
                                        appendLine("Filename: ${info.filename}")
                                        appendLine("Resolution: ${info.resolution}")
                                        appendLine("Duration: ${formatTime(info.duration)}")
                                        appendLine("File Size: ${formatSize(info.size)}")
                                        appendLine("Format: ${info.mimeType}")
                                        appendLine("Date Added: ${fileManager.formatDate(info.dateAdded)}")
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
                        FolderDetailInfoRow("Filename", info.filename, c)
                        FolderDetailInfoRow("Resolution", info.resolution, c)
                        FolderDetailInfoRow("Duration", formatTime(info.duration), c)
                        FolderDetailInfoRow("File Size", formatSize(info.size), c)
                        FolderDetailInfoRow("Format", info.mimeType, c)
                        FolderDetailInfoRow("Date Added", fileManager.formatDate(info.dateAdded), c)
                        if (info.path.isNotEmpty()) {
                            FolderDetailInfoRow(
                                label = "Storage Path",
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
    }
}

@Composable
private fun FolderDetailInfoRow(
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
            Text(label, fontSize = 11.5.sp, color = c.textSecondary)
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
