package com.example.ymediaplayer.ui

import android.app.Activity
import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.example.ymediaplayer.data.FileManager
import com.example.ymediaplayer.data.FileOperationResult
import java.io.File
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.example.ymediaplayer.MainActivity
import com.example.ymediaplayer.data.AppPreferences
import com.example.ymediaplayer.data.MusicItem
import com.example.ymediaplayer.data.MusicRepository
import com.example.ymediaplayer.data.OnlineMusicRepository
import com.example.ymediaplayer.data.online.OnlineChartWindow
import com.example.ymediaplayer.data.online.OnlineCollection
import com.example.ymediaplayer.data.online.OnlineLanguage
import com.example.ymediaplayer.data.online.OnlineMusicSource
import com.example.ymediaplayer.data.online.OnlineSearchTab
import com.example.ymediaplayer.data.online.OnlineVibeFilter
import com.example.ymediaplayer.service.MusicService
import com.example.ymediaplayer.player.LrclibLyricsManager
import com.example.ymediaplayer.player.SongLyrics
import com.example.ymediaplayer.player.LyricLine
import com.example.ymediaplayer.theme.LocalAppColors
import com.example.ymediaplayer.util.OfflineArtistAvatarCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

// ─── Equalizer Presets ────────────────────────────────────────────────────────
data class MusicEqPreset(val name: String, val bands: List<Float>) // 5 bands in dB (-10 to +10)

val defaultEqPresets = listOf(
    MusicEqPreset("Flat", listOf(0f, 0f, 0f, 0f, 0f)),
    MusicEqPreset("Bass Boost", listOf(7f, 5f, 1f, 0f, -1f)),
    MusicEqPreset("Rock", listOf(5f, 3f, -1f, 3f, 6f)),
    MusicEqPreset("Pop", listOf(-1f, 2f, 5f, 2f, -2f)),
    MusicEqPreset("Jazz", listOf(3f, 2f, -1f, 2f, 4f)),
    MusicEqPreset("Electronic", listOf(6f, 4f, 0f, 2f, 5f)),
    MusicEqPreset("Vocal", listOf(-2f, 1f, 6f, 3f, 0f)),
    MusicEqPreset("Acoustic", listOf(3f, 1f, 2f, 3f, 2f)),
    MusicEqPreset("Classical", listOf(4f, 3f, -1f, 2f, 3f)),
    MusicEqPreset("Hip Hop", listOf(6f, 5f, 0f, 2f, 3f))
)

private data class MusicSortOption(val id: String, val label: String, val icon: ImageVector)

private val allMusicSortOptions = listOf(
    MusicSortOption("TITLE", "Title (A to Z)", Icons.Rounded.SortByAlpha),
    MusicSortOption("TITLE_DESC", "Title (Z to A)", Icons.Rounded.SortByAlpha),
    MusicSortOption("ARTIST", "Artist (A to Z)", Icons.Rounded.Person),
    MusicSortOption("ARTIST_DESC", "Artist (Z to A)", Icons.Rounded.Person),
    MusicSortOption("DATE", "Date Added (Newest)", Icons.Rounded.Schedule),
    MusicSortOption("DATE_ASC", "Date Added (Oldest)", Icons.Rounded.Schedule),
    MusicSortOption("DURATION", "Duration (Longest)", Icons.Rounded.Schedule),
    MusicSortOption("DURATION_ASC", "Duration (Shortest)", Icons.Rounded.Schedule),
    MusicSortOption("SIZE", "Size (Largest)", Icons.Rounded.Storage),
    MusicSortOption("SIZE_ASC", "Size (Smallest)", Icons.Rounded.Storage)
)

private fun sortMusicItems(items: List<MusicItem>, order: String): List<MusicItem> = when (order) {
    "TITLE" -> items.sortedBy { it.title.lowercase(Locale.getDefault()) }
    "TITLE_DESC" -> items.sortedByDescending { it.title.lowercase(Locale.getDefault()) }
    "ARTIST" -> items.sortedBy { it.artist.lowercase(Locale.getDefault()) }
    "ARTIST_DESC" -> items.sortedByDescending { it.artist.lowercase(Locale.getDefault()) }
    "DATE" -> items.sortedByDescending { it.id }
    "DATE_ASC" -> items.sortedBy { it.id }
    "DURATION" -> items.sortedByDescending { it.duration }
    "DURATION_ASC" -> items.sortedBy { it.duration }
    "SIZE" -> items.sortedByDescending { it.size }
    "SIZE_ASC" -> items.sortedBy { it.size }
    else -> items
}

@Composable
private fun AllMusicSortMenuButton(sortOrder: String, onSort: (String) -> Unit) {
    val c = LocalAppColors.current
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.size(38.dp)) {
            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort device music", tint = c.accentBlue)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Color.Transparent,
            modifier = Modifier.premiumGlass()
                .border(1.dp, c.glassBorder, RoundedCornerShape(14.dp))
                .shadow(if (c.isMatte && c.isDark) 0.dp else 12.dp, RoundedCornerShape(14.dp))
        ) {
            Text(
                "SORT DEVICE MUSIC",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            HorizontalDivider(color = c.glassBorder)
            allMusicSortOptions.forEach { option ->
                val selected = sortOrder == option.id
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            option.icon,
                            contentDescription = null,
                            tint = if (selected) c.accentBlue else c.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    text = {
                        Text(
                            option.label,
                            color = if (selected) c.accentBlue else c.textPrimary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 14.sp
                        )
                    },
                    trailingIcon = {
                        if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = c.accentBlue)
                    },
                    onClick = {
                        onSort(option.id)
                        expanded = false
                    }
                )
            }
        }
    }
}

// ─── Music Sound Profiles / Modes (Acoustically Tuned) ───────────────────────
enum class MusicSoundMode(
    val id: String,
    val displayName: String,
    val shortName: String,
    val description: String,
    val bands: List<Float>, // 50Hz, 250Hz, 1kHz, 4kHz, 12kHz in dB (-10 to +10)
    val bassBoost: Float,   // 0.0f .. 1.0f
    val virtualizer: Float, // 0.0f .. 1.0f
    val icon: ImageVector
) {
    ORIGINAL(
        id = "ORIGINAL",
        displayName = "Normal",
        shortName = "Normal",
        description = "Original audio, unprocessed exactly as recorded",
        bands = listOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
        bassBoost = 0.0f,
        virtualizer = 0.0f,
        icon = Icons.Rounded.GraphicEq
    ),
    BASS_PUNCH(
        id = "BASS_PUNCH",
        displayName = "Bass Punch",
        shortName = "Bass Punch",
        description = "Warm kick drums and extra punch, even on phone speakers",
        bands = listOf(0f, 7f, -2.5f, 1.5f, 0f),
        bassBoost = 0f,
        virtualizer = 0f,
        icon = Icons.Rounded.Bolt
    ),
    VOCAL_BOOST(
        id = "VOCAL_BOOST",
        displayName = "Vocal Clarity",
        shortName = "Vocals",
        description = "Forward vocals, clearer words and less muddy bass",
        bands = listOf(-2f, -4f, 6f, 2.5f, 0f),
        bassBoost = 0.0f,
        virtualizer = 0f,
        icon = Icons.Rounded.RecordVoiceOver
    ),
    LIVE_STAGE(
        id = "LIVE_STAGE",
        displayName = "Live Stage",
        shortName = "Live Stage",
        description = "Bright drums, lively instruments and crisp detail",
        bands = listOf(0f, 2.5f, -3f, 4.5f, 2f),
        bassBoost = 0f,
        virtualizer = 0f,
        icon = Icons.Rounded.SpatialAudio
    );

    fun next(): MusicSoundMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }

    companion object {
        fun fromId(id: String?): MusicSoundMode {
            return when (id?.uppercase()) {
                "BALANCED", "NORMAL", "ORIGINAL" -> ORIGINAL
                "SPATIAL_3D" -> LIVE_STAGE
                else -> entries.find { it.id.equals(id, ignoreCase = true) } ?: ORIGINAL
            }
        }
    }
}

/**
 * Instant In-App HUD Feedback representation for sound profiles, equalizer modes, and themes.
 * Replaces slow queuing Android system toasts with zero-latency responsive capsule feedback.
 */
data class HudFeedback(
    val id: Long = System.nanoTime(),
    val icon: ImageVector,
    val title: String,
    val subtitle: String = "",
    val accentColor: Color = Color.White
)

// ─── Deterministic Procedural Color Palettes for Album Art Fallbacks ─────────
private val PROCEDURAL_PALETTES = listOf(
    Pair(listOf(Color(0xFF512DA8), Color(0xFF673AB7)), Color(0xFFD1C4E9)), // Royal Purple
    Pair(listOf(Color(0xFF1565C0), Color(0xFF1E88E5)), Color(0xFFBBDEFB)), // Ocean Blue
    Pair(listOf(Color(0xFF00695C), Color(0xFF00897B)), Color(0xFFB2DFDB)), // Deep Teal
    Pair(listOf(Color(0xFFC2185B), Color(0xFFE91E63)), Color(0xFFF8BBD0)), // Crimson Rose
    Pair(listOf(Color(0xFFE65100), Color(0xFFF57C00)), Color(0xFFFFE0B2)), // Vivid Amber
    Pair(listOf(Color(0xFF2E7D32), Color(0xFF43A047)), Color(0xFFC8E6C9)), // Forest Emerald
    Pair(listOf(Color(0xFF4527A0), Color(0xFF7B1FA2)), Color(0xFFE1BEE7)), // Velvet Indigo
    Pair(listOf(Color(0xFF00838F), Color(0xFF00ACC1)), Color(0xFFB2EBF2)), // Electric Cyan
    Pair(listOf(Color(0xFFAD1457), Color(0xFFC2185B)), Color(0xFFFCE4EC)), // Wild Berry
    Pair(listOf(Color(0xFF283593), Color(0xFF3F51B5)), Color(0xFFC5CAE9))  // Midnight Navy
)

fun getProceduralPalette(seed: String): Pair<List<Color>, Color> {
    if (seed.isBlank()) {
        return Pair(listOf(Color(0xFF1E2136), Color(0xFF0E0F1A)), Color(0xFF8E99F3))
    }
    val hash = kotlin.math.abs(seed.hashCode().toLong())
    return PROCEDURAL_PALETTES[(hash % PROCEDURAL_PALETTES.size).toInt()]
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicScreen(
    modifier: Modifier = Modifier,
    onFullScreenChanged: (Boolean) -> Unit = {},
    hasMediaPermission: Boolean = true,
    onRequestPermission: () -> Unit = {},
    showFloatingMiniPlayer: Boolean = false,
    isTabSelected: Boolean = true,
    showOnlineMusicBadge: Boolean = false,
    onOnlineMusicViewed: () -> Unit = {}
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val c = LocalAppColors.current
    val repository = remember { MusicRepository(context) }
    val onlineRepository = remember { OnlineMusicRepository() }
    val appPreferences = remember { AppPreferences(context) }
    val coroutineScope = rememberCoroutineScope()

    var musicMode by remember { mutableStateOf(appPreferences.getMusicSourceMode()) }
    LaunchedEffect(isTabSelected, musicMode, showOnlineMusicBadge) {
        if (isTabSelected && musicMode == "ONLINE" && showOnlineMusicBadge) {
            onOnlineMusicViewed()
        }
    }
    var onlineSongs by remember { mutableStateOf<List<MusicItem>>(emptyList()) }
    var onlineCollections by remember { mutableStateOf<List<OnlineCollection>>(emptyList()) }
    var selectedOnlineCollection by remember { mutableStateOf<OnlineCollection?>(null) }
    var onlineCollectionSongs by remember { mutableStateOf<List<MusicItem>>(emptyList()) }
    var isOnlineCollectionLoading by remember { mutableStateOf(false) }
    var onlineCollectionError by remember { mutableStateOf<String?>(null) }
    var onlineCollectionReloadNonce by remember { mutableIntStateOf(0) }
    var isOnlineLoading by remember { mutableStateOf(false) }
    var onlineError by remember { mutableStateOf<String?>(null) }
    var onlineReloadNonce by remember { mutableIntStateOf(0) }
    var lastDebouncedSearchQuery by remember { mutableStateOf("") }
    var selectedOnlineSource by remember { mutableStateOf(OnlineMusicSource.JIOSAAVN) }
    var selectedOnlineSection by remember { mutableStateOf(OnlineLibrarySection.DISCOVER) }
    var onlineHistorySongs by remember { mutableStateOf(appPreferences.getOnlinePlayedHistory()) }
    var onlineFavoriteSongs by remember { mutableStateOf(appPreferences.getOnlineFavoriteSongs()) }
    val onlineFavoriteUris = remember(onlineFavoriteSongs) {
        onlineFavoriteSongs.mapTo(HashSet()) { it.uri.toString() }
    }
    var selectedOnlineVibe by remember { mutableStateOf(OnlineVibeFilter.TRENDING) }
    var selectedOnlineLanguage by remember { mutableStateOf(OnlineLanguage.ALL) }
    var selectedOnlineWindow by remember { mutableStateOf(OnlineChartWindow.DAY) }
    var selectedOnlineSearchTab by remember { mutableStateOf(OnlineSearchTab.SONGS) }
    var onlineSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var onlineRecentSearches by remember { mutableStateOf(appPreferences.getOnlineRecentSearches()) }
    var onlineSongForOptions by remember { mutableStateOf<MusicItem?>(null) }

    var allSongs by remember { mutableStateOf<List<MusicItem>>(MusicRepository.getCachedMusic() ?: emptyList()) }
    var isLoading by remember { mutableStateOf(MusicRepository.getCachedMusic() == null) }

    val includeRecordings = remember(appPreferences.lastProgressUpdate.longValue) {
        appPreferences.isIncludeAudioRecordingsEnabled()
    }
    val includeRingtones = remember(appPreferences.lastProgressUpdate.longValue) {
        appPreferences.isIncludeRingtonesEnabled()
    }
    val displayableSongs = remember(allSongs, includeRecordings, includeRingtones) {
        val filtered = allSongs.filter { item ->
            when (item.audioCategory) {
                com.example.ymediaplayer.data.AudioCategory.RECORDING -> includeRecordings
                com.example.ymediaplayer.data.AudioCategory.RINGTONE -> includeRingtones
                com.example.ymediaplayer.data.AudioCategory.SONG -> true
            }
        }
        com.example.ymediaplayer.data.deduplicateMusicItems(filtered)
    }

    // Player State
    var mediaController by remember { mutableStateOf<MediaController?>(null) }
    var currentlyPlaying by remember { mutableStateOf<MusicItem?>(MusicService.currentMusicItem.value) }
    var isPlaying by remember { mutableStateOf(false) }
    var showFullScreenPlayer by remember { mutableStateOf(false) }

    LaunchedEffect(showFullScreenPlayer) {
        if (showFullScreenPlayer && currentlyPlaying == null) {
            currentlyPlaying = MusicService.currentMusicItem.value
        }
        onFullScreenChanged(showFullScreenPlayer)
    }

    // Instant HUD message state — collapses previous message immediately on fast sequential taps
    var hudFeedback by remember { mutableStateOf<HudFeedback?>(null) }
    var hudDismissTrigger by remember { mutableLongStateOf(0L) }

    LaunchedEffect(hudDismissTrigger) {
        if (hudDismissTrigger > 0L) {
            kotlinx.coroutines.delay(1300)
            hudFeedback = null
        }
    }

    val showInstantHud: (ImageVector, String, String, Color) -> Unit = { icon, title, subtitle, accentColor ->
        hudFeedback = HudFeedback(
            icon = icon,
            title = title,
            subtitle = subtitle,
            accentColor = accentColor
        )
        hudDismissTrigger = System.currentTimeMillis()
    }

    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }

    // Playback modes
    val isShuffle by remember { MusicService.shuffleEnabled }
    val repeatMode by remember { MusicService.repeatMode } // 0: OFF, 1: ONE, 2: ALL

    // Keep three focused player designs. Existing saved styles are migrated below.
    var artworkStyle by remember {
        val saved = appPreferences.getMusicArtworkStyle().uppercase()
        val normalized = when (saved) {
            "VINYL", "CARD", "SONIC_REACTOR" -> saved
            "WAVE" -> "SONIC_REACTOR"
            else -> "CARD"
        }
        mutableStateOf(normalized)
    }
    var favorites by remember { mutableStateOf(appPreferences.getMusicFavorites()) }
    fun isSongFavorite(song: MusicItem): Boolean {
        val key = song.uri.toString()
        return if (com.example.ymediaplayer.data.OnlineTrackStoreCodec.isOnlineTrackUriString(key)) {
            onlineFavoriteUris.contains(key)
        } else {
            favorites.contains(key)
        }
    }

    fun toggleSongFavorite(song: MusicItem) {
        val key = song.uri.toString()
        if (com.example.ymediaplayer.data.OnlineTrackStoreCodec.isOnlineTrackUriString(key)) {
            appPreferences.toggleOnlineFavorite(song)
            onlineFavoriteSongs = appPreferences.getOnlineFavoriteSongs()
        } else {
            appPreferences.toggleMusicFavorite(key)
            favorites = appPreferences.getMusicFavorites()
        }
    }

    // Library Filtering & Search
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(isSearching) {
        if (isSearching) {
            kotlinx.coroutines.delay(150)
            try { searchFocusRequester.requestFocus() } catch (_: Exception) {}
        }
    }

    LaunchedEffect(musicMode, searchQuery, isSearching) {
        if (musicMode != "ONLINE" || !isSearching || searchQuery.trim().length < 2) {
            onlineSuggestions = emptyList()
            return@LaunchedEffect
        }
        delay(220L)
        onlineSuggestions = onlineRepository.getSearchSuggestions(searchQuery)
    }

    LaunchedEffect(
        musicMode,
        searchQuery,
        selectedOnlineSource,
        selectedOnlineVibe,
        selectedOnlineLanguage,
        selectedOnlineWindow,
        selectedOnlineSearchTab,
        onlineReloadNonce
    ) {
        if (musicMode != "ONLINE") return@LaunchedEffect
        selectedOnlineCollection = null
        onlineCollectionSongs = emptyList()
        onlineCollectionError = null
        val trimmedQuery = searchQuery.trim()
        isOnlineLoading = true
        onlineError = null
        if (trimmedQuery.isNotBlank()) {
            if (selectedOnlineSearchTab == OnlineSearchTab.SONGS) {
                onlineCollections = emptyList()
            } else {
                onlineSongs = emptyList()
            }
            if (lastDebouncedSearchQuery != trimmedQuery) {
                delay(350L)
                lastDebouncedSearchQuery = trimmedQuery
            }
            if (selectedOnlineSearchTab == OnlineSearchTab.SONGS) {
                onlineRepository.searchSongs(selectedOnlineSource, trimmedQuery).fold(
                    onSuccess = { tracks -> onlineSongs = tracks },
                    onFailure = { error -> onlineError = error.message ?: "Could not search online songs" }
                )
            } else {
                onlineRepository.searchCollections(selectedOnlineSource, trimmedQuery, selectedOnlineSearchTab).fold(
                    onSuccess = { cols -> onlineCollections = cols },
                    onFailure = { error -> onlineError = error.message ?: "Could not search ${selectedOnlineSearchTab.label.lowercase()}" }
                )
            }
            if (trimmedQuery.length >= 2) {
                delay(450L)
                appPreferences.addOnlineRecentSearch(trimmedQuery)
                onlineRecentSearches = appPreferences.getOnlineRecentSearches()
            }
        } else {
            lastDebouncedSearchQuery = ""
            onlineCollections = emptyList()
            onlineRepository.getDiscoveryTracks(
                source = selectedOnlineSource,
                vibe = selectedOnlineVibe,
                language = selectedOnlineLanguage,
                window = selectedOnlineWindow
            ).fold(
                onSuccess = { tracks -> onlineSongs = tracks },
                onFailure = { error -> onlineError = error.message ?: "Could not load online music" }
            )
        }
        isOnlineLoading = false
    }

    LaunchedEffect(selectedOnlineCollection, onlineCollectionReloadNonce) {
        val col = selectedOnlineCollection ?: return@LaunchedEffect
        isOnlineCollectionLoading = true
        onlineCollectionError = null
        onlineCollectionSongs = emptyList()
        onlineRepository.getCollectionTracks(col).fold(
            onSuccess = { tracks -> onlineCollectionSongs = tracks },
            onFailure = { error -> onlineCollectionError = error.message ?: "Could not load ${col.title}" }
        )
        isOnlineCollectionLoading = false
    }

    var selectedCategory by remember { mutableStateOf("Explore") } // Default to Explore screen on music open
    var selectedArtist by remember { mutableStateOf<String?>(null) }
    var selectedAlbum by remember { mutableStateOf<Long?>(null) }
    var selectedPlaylist by remember { mutableStateOf<String?>(null) }
    var playlists by remember { mutableStateOf(appPreferences.getPlaylists()) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var songForContextMenu by remember { mutableStateOf<MusicItem?>(null) }
    var songForAddToPlaylist by remember { mutableStateOf<MusicItem?>(null) }
    var songPendingDelete by remember { mutableStateOf<MusicItem?>(null) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    val fileManager = remember { FileManager(context) }
    var mostPlayedSongs by remember { mutableStateOf<List<MusicItem>>(emptyList()) }
    var sortOrder by remember { mutableStateOf("TITLE") } // "TITLE", "ARTIST", "DURATION"
    var showSortMenu by remember { mutableStateOf(false) }
    var allMusicFilter by remember { mutableStateOf("ALL") }
    var showAllMusicSortMenu by remember { mutableStateOf(false) }

    // Handle back button when searching or viewing an artist, album, or playlist drilldown
    BackHandler(enabled = selectedOnlineCollection != null || isSearching || searchQuery.isNotEmpty() || selectedArtist != null || selectedAlbum != null || selectedPlaylist != null) {
        if (selectedOnlineCollection != null) {
            selectedOnlineCollection = null
            onlineCollectionSongs = emptyList()
            onlineCollectionError = null
        } else if (selectedArtist != null) {
            selectedArtist = null
        } else if (selectedAlbum != null) {
            selectedAlbum = null
        } else if (selectedPlaylist != null) {
            selectedPlaylist = null
        } else if (searchQuery.isNotEmpty()) {
            searchQuery = ""
        } else if (isSearching) {
            isSearching = false
        }
    }

    // Sheets & Dialogs
    var showVisualStyleDialog by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showSongInfoDialog by remember { mutableStateOf(false) }
    var songInfoTarget by remember { mutableStateOf<MusicItem?>(null) }

    // Sleep Timer
    val sleepTimerSecondsRemaining by remember { MusicService.sleepTimerSecondsRemaining }

    // Audio Effects & Sound Profile State (synced globally through MusicService)
    val eqEnabled by remember { MusicService.isEqEnabled }
    val selectedPresetName by remember { MusicService.currentPresetName }
    val bandLevels by remember { MusicService.currentEqBands }
    val bassBoostStrength by remember { MusicService.currentBassBoost }
    val virtualizerStrength by remember { MusicService.currentVirtualizer }
    val soundMode by remember { MusicService.currentSoundMode }

    LaunchedEffect(Unit) {
        MusicService.initPreferencesState(context)
    }

    fun applySoundMode(mode: MusicSoundMode, notify: Boolean = true) {
        MusicService.applySoundMode(context, mode)
        if (notify) {
            showInstantHud(
                mode.icon,
                mode.displayName,
                mode.description,
                c.accentBlue
            )
        }
    }

    fun applyBandLevel(bandIndex: Int, gainDb: Float) {
        MusicService.applyBandLevel(context, bandIndex, gainDb)
    }

    fun applyPreset(preset: MusicEqPreset) {
        MusicService.applyPreset(context, preset)
    }

    fun applyBassBoost(value: Float) {
        MusicService.applyBassBoost(context, value)
    }

    fun applyVirtualizer(value: Float) {
        MusicService.applyVirtualizer(context, value)
    }

    fun toggleEqEnabled(enabled: Boolean) {
        MusicService.setEqEnabled(context, enabled)
    }

    // Handle back button when full screen player is open
    BackHandler(enabled = showFullScreenPlayer) {
        showFullScreenPlayer = false
    }

    // Listen for notification deep link tap / mini player tap from other screens
    LaunchedEffect(MainActivity.openMusicTrigger.value) {
        if (MainActivity.openMusicTrigger.value) {
            val liveSong = MusicService.currentMusicItem.value
            if (liveSong != null) {
                currentlyPlaying = liveSong
            }
            showFullScreenPlayer = true
            MainActivity.openMusicTrigger.value = false
        }
    }

    // Periodic position update (supports both ExoPlayer and LibVLC compatibility engine)
    LaunchedEffect(mediaController, showFullScreenPlayer) {
        while (isActive) {
            val usingFallback = MusicService.isUsingFallbackEngine.value
            val playing = if (usingFallback) {
                MusicService.isMusicPlaying.value
            } else {
                mediaController?.isPlaying ?: (MusicService.playerInstance?.isPlaying == true)
            }
            val rawPosition = if (usingFallback) {
                MusicService.getPlaybackPositionMs()
            } else {
                (mediaController?.currentPosition ?: 0L).coerceAtLeast(0L)
            }
            val nextPosition = if (showFullScreenPlayer) rawPosition else (rawPosition / 500L) * 500L
            val nextDuration = if (usingFallback) {
                MusicService.getPlaybackDurationMs().coerceAtLeast(0L)
            } else {
                (mediaController?.duration ?: 0L).coerceAtLeast(0L)
            }

            if (isPlaying != playing) isPlaying = playing
            if (currentPosition != nextPosition) currentPosition = nextPosition
            if (duration != nextDuration) duration = nextDuration

            delay(
                when {
                    playing && showFullScreenPlayer -> 250L
                    playing -> 750L
                    else -> 1500L
                }
            )
        }
    }

    val musicStatusMsg by remember { MusicService.playbackStatusMessage }
    LaunchedEffect(musicStatusMsg) {
        val msg = musicStatusMsg
        if (!msg.isNullOrBlank()) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            MusicService.playbackStatusMessage.value = null
        }
    }

    fun playSongForce(song: MusicItem, queue: List<MusicItem> = displayableSongs) {
        MusicService.isMiniPlayerDismissed.value = false
        MusicService.currentPlaylist = queue.ifEmpty { listOf(song) }
        MusicService.currentSongIndex = MusicService.currentPlaylist.indexOfFirst { it.uri == song.uri }
        currentlyPlaying = song
        if (com.example.ymediaplayer.data.OnlineTrackStoreCodec.isOnlineTrackUriString(song.uri.toString())) {
            appPreferences.recordOnlineSongPlayed(song)
            onlineHistorySongs = appPreferences.getOnlinePlayedHistory()
        }
        MusicService.playSong(song)

    }

    // Keep most played songs shelf updated
    LaunchedEffect(displayableSongs, currentlyPlaying) {
        val topUris = appPreferences.getTopPlayedUris(10)
        mostPlayedSongs = com.example.ymediaplayer.data.deduplicateMusicItems(
            topUris.mapNotNull { uriStr -> displayableSongs.find { it.uri.toString() == uriStr } }
        )
    }

    val playNext: () -> Unit = { MusicService.playNext() }
    val playPrev: () -> Unit = { MusicService.playPrevious() }

    val handleMusicDelete = rememberFileOperationHandler(
        onSuccess = {
            val s = songPendingDelete
            if (s != null) MusicService.removeDeletedSong(s.uri)
            MusicRepository.invalidateCache()
            coroutineScope.launch {
                val list = repository.getMusicFiles(forceRefresh = true)
                allSongs = list
                if (s != null && currentlyPlaying?.uri == s.uri) {
                    currentlyPlaying = MusicService.currentMusicItem.value?.takeUnless { it.uri == s.uri }
                    if (currentlyPlaying == null) {
                        MusicService.stopMusic()
                        showFullScreenPlayer = false
                    }
                }
                songPendingDelete = null
                Toast.makeText(context, "Track deleted", Toast.LENGTH_SHORT).show()
            }
        },
        onFailure = { message ->
            songPendingDelete = null
            Toast.makeText(context, "Failed to delete: $message", Toast.LENGTH_LONG).show()
        },
        onCancelled = { songPendingDelete = null }
    )

    val songDownloads by com.example.ymediaplayer.data.online.OnlineMusicDownloader.downloads.collectAsState()
    val completedDownloadRev by com.example.ymediaplayer.data.online.OnlineMusicDownloader.completedRevision.collectAsState()

    val triggerSongDownload: (MusicItem) -> Unit = { target ->
        view.performHaptic(HapticType.LIGHT)
        showInstantHud(Icons.Rounded.Download, "Downloading Song", "${target.title} → AllRounderPlayer/Offline Music", c.accentBlue)
        com.example.ymediaplayer.data.online.OnlineMusicDownloader.enqueueDownload(context, target) { ok, message ->
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
            if (ok) {
                showInstantHud(Icons.Rounded.DownloadDone, "Downloaded", "${target.title} saved to Offline Music", c.accentGreen)
            }
        }
    }

    // Initial load & refresh on offline download completion
    LaunchedEffect(Unit) {
        val songs = repository.getMusicFiles()
        allSongs = songs
        isLoading = false
        if (MusicService.currentPlaylist.isEmpty()) MusicService.currentPlaylist = songs
        if (currentlyPlaying == null && MusicService.currentMusicItem.value != null) {
            currentlyPlaying = MusicService.currentMusicItem.value
        }
    }
    LaunchedEffect(completedDownloadRev) {
        if (completedDownloadRev > 0L) {
            allSongs = repository.getMusicFiles(forceRefresh = true)
        }
    }

    // Connect MediaController
    DisposableEffect(Unit) {
        val sessionToken = SessionToken(context, ComponentName(context, MusicService::class.java))
        val controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlayingState: Boolean) {
                isPlaying = isPlayingState
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (!MusicService.isUsingFallbackEngine.value) {
                    isPlaying = mediaController?.isPlaying == true
                }
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!MusicService.isUsingFallbackEngine.value) {
                    isPlaying = mediaController?.isPlaying == true
                }
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (mediaItem != null) {
                    val mediaId = mediaItem.mediaId
                    val uriStr = mediaItem.localConfiguration?.uri?.toString()
                    val nextSong = (allSongs + onlineSongs).find {
                        (mediaId.isNotBlank() && it.id.toString() == mediaId) || it.uri.toString() == uriStr
                    } ?: MusicService.currentMusicItem.value
                    if (nextSong != null) {
                        currentlyPlaying = nextSong
                        MusicService.currentMusicItem.value = nextSong
                        MusicService.nowPlayingTitle.value = nextSong.title
                        MusicService.nowPlayingArtist.value = nextSong.artist
                        MusicService.nowPlayingArtUri.value = nextSong.albumArtUri
                        val idx = MusicService.currentPlaylist.indexOfFirst { it.id == nextSong.id }
                        if (idx >= 0) MusicService.currentSongIndex = idx
                    }
                }
            }

        }

        controllerFuture.addListener({
            val controller = controllerFuture.get()
            mediaController = controller
            controller.addListener(listener)

            isPlaying = controller.isPlaying
            val currentMediaItem = controller.currentMediaItem
            if (currentMediaItem != null) {
                val mediaId = currentMediaItem.mediaId
                val uriStr = currentMediaItem.localConfiguration?.uri?.toString()
                val found = (allSongs + onlineSongs).find {
                    (mediaId.isNotBlank() && it.id.toString() == mediaId) || it.uri.toString() == uriStr
                } ?: MusicService.currentMusicItem.value
                if (found != null) {
                    currentlyPlaying = found
                }
            } else if (MusicService.currentMusicItem.value != null) {
                currentlyPlaying = MusicService.currentMusicItem.value
            }

            // If notification deep link was triggered before controller connected
            if (MainActivity.openMusicTrigger.value) {
                showFullScreenPlayer = true
                MainActivity.openMusicTrigger.value = false
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            mediaController?.removeListener(listener)
            MediaController.releaseFuture(controllerFuture)
            MusicService.onPlayNextAction = null
            MusicService.onPlayPrevAction = null
            MusicService.onPauseAction = null
            MusicService.onStopAction = null
            MusicService.onTogglePlayPauseAction = null
        }
    }

    // ─── Sync now-playing state to MusicService companion so Video tab can show indicator & controls ───
    LaunchedEffect(currentlyPlaying, isPlaying, allSongs, mediaController) {
        if (MusicService.isMiniPlayerDismissed.value) {
            MusicService.isMusicPlaying.value = false
            return@LaunchedEffect
        }
        val controller = mediaController
        val resolvedPlaying = if (MusicService.isUsingFallbackEngine.value) {
            MusicService.isMusicPlaying.value
        } else {
            controller?.isPlaying ?: MusicService.playerInstance?.isPlaying ?: isPlaying
        }
        MusicService.isMusicPlaying.value = resolvedPlaying && currentlyPlaying != null
        val song = currentlyPlaying
        if (song != null) {
            MusicService.currentMusicItem.value = song
            MusicService.nowPlayingTitle.value = song.title
            MusicService.nowPlayingArtist.value = song.artist
            MusicService.nowPlayingArtUri.value = song.albumArtUri

        }
        MusicService.onPlayNextAction = playNext
        MusicService.onPlayPrevAction = playPrev
        MusicService.onPauseAction = {
            if (!MusicService.isUsingFallbackEngine.value) {
                mediaController?.pause()
            }
        }
        MusicService.onStopAction = {
            currentlyPlaying = null
            if (!MusicService.isUsingFallbackEngine.value) {
                mediaController?.stop()
            }
        }
        MusicService.onTogglePlayPauseAction = {
            mediaController?.let { controller ->
                if (controller.isPlaying) controller.pause() else controller.play()
            }
        }
    }

    // Keep currentlyPlaying in sync if MusicService advances track in background
    val serviceCurrentSong by remember { MusicService.currentMusicItem }
    LaunchedEffect(serviceCurrentSong) {
        if (serviceCurrentSong == null) {
            currentlyPlaying = null
        } else if (currentlyPlaying?.id != serviceCurrentSong?.id) {
            currentlyPlaying = serviceCurrentSong
            serviceCurrentSong?.let { active ->
                if (com.example.ymediaplayer.data.OnlineTrackStoreCodec.isOnlineTrackUriString(active.uri.toString())) {
                    appPreferences.recordOnlineSongPlayed(active)
                    onlineHistorySongs = appPreferences.getOnlinePlayedHistory()
                }
            }
        }
    }

    // ─── Smart Category Partitioning: Pure Music vs Call Recordings vs Ringtones ──
    val pureSongs = remember(displayableSongs) {
        displayableSongs.filter { it.audioCategory == com.example.ymediaplayer.data.AudioCategory.SONG }
    }
    val recordingSongs = remember(allSongs) {
        allSongs.filter { it.audioCategory == com.example.ymediaplayer.data.AudioCategory.RECORDING }
    }
    val ringtoneSongs = remember(allSongs) {
        allSongs.filter { it.audioCategory == com.example.ymediaplayer.data.AudioCategory.RINGTONE }
    }

    // ─── Online Streaming Data Groupings ──────────────────────────────────────────
    val effectiveSongs = remember(pureSongs, displayableSongs) {
        if (pureSongs.isNotEmpty()) pureSongs else displayableSongs
    }
    val artistsMap = remember(effectiveSongs) {
        effectiveSongs.groupBy { it.artist.ifBlank { "Unknown Artist" } }
    }
    val albumsMap = remember(effectiveSongs) {
        effectiveSongs.groupBy { it.albumId }
    }
    val quickPicks = remember(effectiveSongs) {
        if (effectiveSongs.size > 9) effectiveSongs.shuffled().take(9) else effectiveSongs
    }
    val topArtists = remember(artistsMap) {
        artistsMap.toList().sortedByDescending { it.second.size }
    }
    var cachedArtistAvatars by remember { mutableStateOf<Map<String, Uri>>(emptyMap()) }
    LaunchedEffect(topArtists) {
        val artistsToShow = topArtists.take(8)
        cachedArtistAvatars = OfflineArtistAvatarCache.cacheArtists(context, artistsToShow)
        val onlineAvatars = OfflineArtistAvatarCache.fetchOnlineArtistAvatars(context, artistsToShow)
        if (onlineAvatars.isNotEmpty()) {
            cachedArtistAvatars = cachedArtistAvatars + onlineAvatars
        }
    }
    val featuredAlbums = remember(albumsMap) {
        albumsMap.toList()
    }
    val recentlyAddedSongs = remember(effectiveSongs) {
        effectiveSongs.sortedByDescending { it.id }.take(10)
    }

    val totalMusicSize = remember(displayableSongs) { displayableSongs.sumOf { it.size } }
    val totalMusicCount = remember(displayableSongs) { displayableSongs.size }

    LaunchedEffect(totalMusicCount, totalMusicSize) {
        MusicService.totalTracksCount.intValue = totalMusicCount
        MusicService.totalTracksSize.longValue = totalMusicSize
    }

    var randomFeaturedSong by remember { mutableStateOf<MusicItem?>(null) }
    var wasTabSelected by remember { mutableStateOf(false) }

    // Always refresh Featured Pick when switching from Video or MYCinema to Music tab
    LaunchedEffect(isTabSelected, effectiveSongs) {
        val pool = effectiveSongs
        if (isTabSelected && !wasTabSelected) {
            if (pool.isNotEmpty()) {
                val candidateList = if (randomFeaturedSong != null && pool.size > 1) {
                    pool.filter { it.id != randomFeaturedSong?.id }
                } else pool
                randomFeaturedSong = candidateList.randomOrNull() ?: pool.firstOrNull()
            }
        } else if (randomFeaturedSong == null && pool.isNotEmpty()) {
            randomFeaturedSong = pool.randomOrNull() ?: pool.firstOrNull()
        }
        wasTabSelected = isTabSelected
    }

    val recentlyPlayedUris = remember(displayableSongs, appPreferences.lastProgressUpdate.longValue) {
        appPreferences.getRecentlyPlayedMusicUris()
    }
    val recentlyPlayedSongs = remember(displayableSongs, recentlyPlayedUris) {
        if (recentlyPlayedUris.isEmpty()) emptyList()
        else {
            val map = displayableSongs.associateBy { it.uri.toString() }
            com.example.ymediaplayer.data.deduplicateMusicItems(recentlyPlayedUris.mapNotNull { map[it] })
        }
    }

    // Auto-fallback if active category gets toggled off in settings
    LaunchedEffect(includeRecordings, includeRingtones) {
        if (!includeRecordings && selectedCategory == "Recordings") {
            selectedCategory = "Tracks"
        }
        if (!includeRingtones && selectedCategory == "Ringtones") {
            selectedCategory = "Tracks"
        }
    }

    // Filter and sort songs for Tracks & Favorites views
    val filteredSongs = remember(displayableSongs, pureSongs, recordingSongs, ringtoneSongs, searchQuery, selectedCategory, sortOrder, favorites, recentlyPlayedSongs) {
        var list = when (selectedCategory) {
            "Favorites" -> displayableSongs.filter { favorites.contains(it.uri.toString()) }
            "Recent" -> recentlyPlayedSongs
            "Tracks" -> pureSongs
            "Recordings" -> recordingSongs
            "Ringtones" -> ringtoneSongs
            else -> displayableSongs
        }
        if (searchQuery.isNotBlank()) {
            list = list.filter {
                it.title.contains(searchQuery, ignoreCase = true) ||
                it.artist.contains(searchQuery, ignoreCase = true) ||
                it.album.contains(searchQuery, ignoreCase = true)
            }
        }
        sortMusicItems(list, sortOrder)
    }

    val allMusicFilterOptions = buildList {
        add("ALL" to "All")
        add("SONGS" to "Songs")
        if (includeRecordings) add("RECORDINGS" to "Recordings")
        if (includeRingtones) add("RINGTONES" to "Ringtones")
        add("FAVORITES" to "Favorites")
    }
    val allMusicDeviceSongs = remember(
        displayableSongs, pureSongs, recordingSongs, ringtoneSongs, favorites,
        allMusicFilter, searchQuery, sortOrder
    ) {
        val source = when (allMusicFilter) {
            "SONGS" -> pureSongs
            "RECORDINGS" -> recordingSongs
            "RINGTONES" -> ringtoneSongs
            "FAVORITES" -> displayableSongs.filter { favorites.contains(it.uri.toString()) }
            else -> displayableSongs
        }
        val searched = if (searchQuery.isBlank()) source else source.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.artist.contains(searchQuery, ignoreCase = true) ||
                it.album.contains(searchQuery, ignoreCase = true)
        }
        sortMusicItems(searched, sortOrder)
    }

    val searchMatchingSongs = remember(displayableSongs, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else displayableSongs.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
            it.artist.contains(searchQuery, ignoreCase = true) ||
            it.album.contains(searchQuery, ignoreCase = true)
        }
    }
    val searchMatchingArtists = remember(topArtists, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else topArtists.filter { it.first.contains(searchQuery, ignoreCase = true) }
    }
    val searchMatchingAlbums = remember(featuredAlbums, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else featuredAlbums.filter { (_, songs) ->
            val albumName = songs.firstOrNull()?.album ?: ""
            val artistName = songs.firstOrNull()?.artist ?: ""
            albumName.contains(searchQuery, ignoreCase = true) || artistName.contains(searchQuery, ignoreCase = true)
        }
    }

    // Hoisted scroll states so opening Artist/Album/Playlist/Collection/Search keeps exact scroll on Back
    val exploreListState = rememberLazyListState()
    val recentListState = rememberLazyListState()
    val tracksListState = rememberLazyListState()
    val recordingsListState = rememberLazyListState()
    val ringtonesListState = rememberLazyListState()
    val artistsListState = rememberLazyListState()
    val albumsListState = rememberLazyListState()
    val favoritesListState = rememberLazyListState()
    val playlistsListState = rememberLazyListState()
    val offlineSearchListState = rememberLazyListState()
    val onlineFeedListState = rememberLazyListState()
    val onlineHistoryListState = rememberLazyListState()
    val onlineFavoritesListState = rememberLazyListState()
    val onlineSearchListState = rememberLazyListState()
    val onlineCollectionListState = rememberLazyListState()

    val headerScrollHolder = remember {
        object {
            var maxHeightPx: Int = 0
        }
    }
    var headerOffsetPx by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(musicMode, selectedArtist, selectedAlbum, selectedOnlineCollection, selectedCategory, selectedOnlineSection, selectedOnlineSearchTab) {
        headerOffsetPx = 0f
    }
    val musicHeaderNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val maxHide = headerScrollHolder.maxHeightPx.toFloat()
                if (maxHide <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                val dy = available.y
                val current = headerOffsetPx.coerceIn(-maxHide, 0f)
                if ((dy < 0f && current > -maxHide) || (dy > 0f && current < 0f)) {
                    val next = (current + dy).coerceIn(-maxHide, 0f)
                    headerOffsetPx = next
                    return Offset(0f, next - current)
                }
                return Offset.Zero
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ─── Top Bar & Navigation ───────────────────────────────────────
            if (selectedArtist != null) {
                // Artist Drill-down Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { selectedArtist = null },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = c.textPrimary, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ARTIST", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.accentBlue, letterSpacing = 1.sp)
                        Text(selectedArtist!!, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else if (selectedAlbum != null) {
                // Album Drill-down Top Bar
                val albumSongs = albumsMap[selectedAlbum] ?: emptyList()
                val albumTitle = albumSongs.firstOrNull()?.album ?: "Album"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { selectedAlbum = null },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = c.textPrimary, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ALBUM", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.accentBlue, letterSpacing = 1.sp)
                        Text(albumTitle, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .clipToBounds()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val fullH = placeable.height
                            headerScrollHolder.maxHeightPx = fullH
                            val offsetInt = headerOffsetPx.roundToInt().coerceIn(-fullH, 0)
                            val visibleH = (fullH + offsetInt).coerceAtLeast(0)
                            layout(placeable.width, visibleH) {
                                placeable.placeRelative(0, offsetInt)
                            }
                        }
                ) {
                        // Standard Online Top Bar with Full-Width Search (Just like Video mode)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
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
                            modifier = Modifier.weight(1f),
                            decorationBox = { innerTextField ->
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search songs, artists, albums...",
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

                // Library source toggle. Online (YouTube Music & JioSaavn) comes first by default,
                // while remembering whichever section the user last visited.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(c.cardBg)
                        .border(1.dp, c.glassBorder, RoundedCornerShape(15.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        Triple("ONLINE", "Online", Icons.Rounded.Cloud),
                        Triple("OFFLINE", "Offline", Icons.Rounded.DownloadForOffline)
                    ).forEach { (mode, label, icon) ->
                        val selected = musicMode == mode
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (selected) c.accentBlue else Color.Transparent)
                                .holdActionHint {
                                    if (mode == "ONLINE") {
                                        if (selected) "Online music streaming is active" else "Switch to Online JioSaavn & YT Music"
                                    } else {
                                        if (selected) "Offline device music is active" else "Switch to Offline songs on your phone"
                                    }
                                }
                                .clickable {
                                    musicMode = mode
                                    appPreferences.setMusicSourceMode(mode)
                                    selectedCategory = "Explore"
                                    if (mode == "OFFLINE") onlineError = null
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = if (selected) c.onAccent else c.textSecondary)
                                if (mode == "ONLINE" && showOnlineMusicBadge && !selected) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 3.dp, y = (-2).dp)
                                            .size(6.5.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFFF2D55))
                                            .border(0.8.dp, c.cardBg, CircleShape)
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(label, color = if (selected) c.onAccent else c.textPrimary, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                        }
                    }
                }

                if (musicMode == "ONLINE" && selectedOnlineCollection == null) {
                    OnlineSourceToggleRow(
                        selectedSource = selectedOnlineSource,
                        onSelect = { src ->
                            selectedOnlineSection = OnlineLibrarySection.DISCOVER
                            if (selectedOnlineSource != src) {
                                selectedOnlineSource = src
                                onlineSongs = emptyList()
                                onlineCollections = emptyList()
                                onlineError = null
                            }
                        }
                    )
                    if (isSearching || searchQuery.isNotBlank()) {
                        OnlineSearchControls(
                            selectedTab = selectedOnlineSearchTab,
                            suggestions = onlineSuggestions,
                            recentSearches = onlineRecentSearches,
                            searchQuery = searchQuery,
                            onSelectTab = { selectedOnlineSearchTab = it },
                            onPickQuery = { picked ->
                                searchQuery = picked
                                isSearching = true
                            },
                            onClearRecent = {
                                appPreferences.clearOnlineRecentSearches()
                                onlineRecentSearches = emptyList()
                            }
                        )
                    } else {
                        OnlineFilterControls(
                            selectedSection = selectedOnlineSection,
                            historyCount = onlineHistorySongs.size,
                            favoritesCount = onlineFavoriteSongs.size,
                            selectedVibe = selectedOnlineVibe,
                            selectedLanguage = selectedOnlineLanguage,
                            selectedWindow = selectedOnlineWindow,
                            onSelectSection = { selectedOnlineSection = it },
                            onSelectVibe = { selectedOnlineVibe = it },
                            onSelectLanguage = { selectedOnlineLanguage = it },
                            onSelectWindow = { selectedOnlineWindow = it }
                        )
                    }
                }

                // ─── Modern Online Category Pills ───────────────────────────
                if (musicMode == "OFFLINE" && !isSearching && searchQuery.isEmpty()) {
                    val categories = remember(includeRecordings, includeRingtones) {
                        buildList {
                            add("Explore" to Icons.Rounded.AutoAwesome)
                            add("Recent" to Icons.Rounded.History)
                            add("Tracks" to Icons.Rounded.MusicNote)
                            if (includeRecordings) {
                                add("Recordings" to Icons.Rounded.Mic)
                            }
                            if (includeRingtones) {
                                add("Ringtones" to Icons.Rounded.NotificationsActive)
                            }
                            add("Artists" to Icons.Rounded.Person)
                            add("Albums" to Icons.Rounded.Album)
                            add("Playlists" to Icons.AutoMirrored.Rounded.PlaylistPlay)
                            add("Favorites" to Icons.Rounded.Favorite)
                        }
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(categories, key = { it.first }) { (cat, icon) ->
                            val selected = selectedCategory == cat
                            val chipBackground by animateColorAsState(
                                if (selected) c.accentBlue else c.cardBgElevated,
                                tween(220, easing = FastOutSlowInEasing), label = "musicCategoryBackground"
                            )
                            val chipShape = RoundedCornerShape(16.dp)
                            val countLabel = when (cat) {
                                "Recent" -> " (${recentlyPlayedSongs.size})"
                                "Tracks" -> " (${pureSongs.size})"
                                "Recordings" -> " (${recordingSongs.size})"
                                "Ringtones" -> " (${ringtoneSongs.size})"
                                "Artists" -> " (${artistsMap.size})"
                                "Albums" -> " (${albumsMap.size})"
                                "Playlists" -> " (${playlists.size})"
                                "Favorites" -> " (${favorites.size})"
                                else -> ""
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .shadow(if (selected) 6.dp else 2.dp, chipShape, ambientColor = c.cardShadowColor, spotColor = c.cardShadowColor)
                                    .clip(chipShape)
                                    .background(chipBackground)
                                    .heightIn(min = 44.dp)
                                    .border(
                                        1.3.dp,
                                        if (selected) (if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.glassBorder) else Brush.verticalGradient(listOf(Color.White.copy(0.45f), Color.White.copy(0.12f))))
                                        else (if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.glassBorder) else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.cardBorderShadow))),
                                        chipShape
                                    )
                                    .bounceClick(
                                        holdHint = {
                                            if (selected) "Viewing offline $cat" else "Browse offline $cat"
                                        }
                                    ) { selectedCategory = cat }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    icon,
                                    contentDescription = null,
                                    tint = if (selected) c.onAccent else if (cat == "Favorites") Color(0xFFFF4D6D) else c.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "$cat$countLabel",
                                    color = if (selected) c.onAccent else c.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
                }
            }

            // ─── Main Content Body ───────────────────────────────────────────
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .nestedScroll(musicHeaderNestedScroll)
            ) {
            if (isLoading && musicMode == "OFFLINE") {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.accentBlue, strokeWidth = 3.dp)
                }
            } else if (musicMode == "ONLINE") {
                val activeCollection = selectedOnlineCollection
                val showingPersonalOnlineTab = activeCollection == null &&
                    searchQuery.isBlank() &&
                    selectedOnlineSection != OnlineLibrarySection.DISCOVER
                val showRanked = searchQuery.isBlank() &&
                    activeCollection == null &&
                    selectedOnlineSection == OnlineLibrarySection.DISCOVER &&
                    selectedOnlineVibe == OnlineVibeFilter.TRENDING
                val visibleSongs = when {
                    activeCollection != null -> onlineCollectionSongs
                    showingPersonalOnlineTab && selectedOnlineSection == OnlineLibrarySection.HISTORY -> onlineHistorySongs
                    showingPersonalOnlineTab && selectedOnlineSection == OnlineLibrarySection.FAVORITES -> onlineFavoriteSongs
                    else -> onlineSongs
                }
                val showingCollections = activeCollection == null &&
                    searchQuery.isNotBlank() &&
                    selectedOnlineSearchTab != OnlineSearchTab.SONGS
                val loadingNow = if (activeCollection != null) isOnlineCollectionLoading else (isOnlineLoading && !showingPersonalOnlineTab)
                val activeListEmpty = if (showingCollections) onlineCollections.isEmpty() else visibleSongs.isEmpty()

                when {
                    activeCollection == null && !showingPersonalOnlineTab && loadingNow && activeListEmpty -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = c.accentBlue, strokeWidth = 3.dp)
                        }
                    }
                    activeCollection == null && !showingPersonalOnlineTab && onlineError != null && activeListEmpty -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(28.dp)) {
                                Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(54.dp))
                                Spacer(Modifier.height(12.dp))
                                Text("Online music is unavailable", color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(6.dp))
                                Text(onlineError.orEmpty(), color = c.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
                                Spacer(Modifier.height(16.dp))
                                OutlinedButton(onClick = { onlineError = null; onlineReloadNonce++ }) { Text("Try again") }
                            }
                        }
                    }
                    showingPersonalOnlineTab && visibleSongs.isEmpty() -> {
                        val isHist = selectedOnlineSection == OnlineLibrarySection.HISTORY
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(28.dp)) {
                                Icon(
                                    imageVector = if (isHist) Icons.Rounded.History else Icons.Rounded.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (isHist) c.accentBlue else Color(0xFFFF4D6D),
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = if (isHist) "No online song history yet" else "No online favorites yet",
                                    color = c.textPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = if (isHist) {
                                        "Songs played from JioSaavn & YouTube Music appear here (up to 100)"
                                    } else {
                                        "Tap the heart button on any JioSaavn or YouTube Music song to save it here"
                                    },
                                    color = c.textSecondary,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                    activeCollection == null && showingCollections && onlineCollections.isEmpty() -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No ${selectedOnlineSearchTab.label.lowercase()} found", color = c.textSecondary, fontSize = 14.sp)
                        }
                    }
                    activeCollection == null && !showingCollections && visibleSongs.isEmpty() -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No online tracks found", color = c.textSecondary, fontSize = 14.sp)
                        }
                    }
                    else -> LazyColumn(
                        state = when {
                            activeCollection != null -> onlineCollectionListState
                            searchQuery.isNotBlank() -> onlineSearchListState
                            selectedOnlineSection == OnlineLibrarySection.HISTORY -> onlineHistoryListState
                            selectedOnlineSection == OnlineLibrarySection.FAVORITES -> onlineFavoritesListState
                            else -> onlineFeedListState
                        },
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = if (currentlyPlaying != null) 210.dp else 120.dp)
                    ) {
                        item(key = "music_online_top_anchor") { Spacer(Modifier.height(1.dp)) }
                        if (activeCollection != null) {
                            item {
                                OnlineCollectionHeaderCard(
                                    collection = activeCollection,
                                    trackCount = visibleSongs.size,
                                    onBack = {
                                        selectedOnlineCollection = null
                                        onlineCollectionSongs = emptyList()
                                        onlineCollectionError = null
                                    },
                                    onPlayAll = {
                                        visibleSongs.firstOrNull()?.let { first -> playSongForce(first, visibleSongs) }
                                    },
                                    onShuffleAll = {
                                        val shuffled = visibleSongs.shuffled()
                                        shuffled.firstOrNull()?.let { first -> playSongForce(first, shuffled) }
                                    }
                                )
                            }
                            if (isOnlineCollectionLoading && visibleSongs.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(color = c.accentBlue, strokeWidth = 3.dp)
                                    }
                                }
                            } else if (onlineCollectionError != null && visibleSongs.isEmpty()) {
                                item {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 32.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(44.dp))
                                        Spacer(Modifier.height(10.dp))
                                        Text(onlineCollectionError.orEmpty(), color = c.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
                                        Spacer(Modifier.height(12.dp))
                                        OutlinedButton(onClick = { onlineCollectionError = null; onlineCollectionReloadNonce++ }) {
                                            Text("Try again")
                                        }
                                    }
                                }
                            } else if (visibleSongs.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("No tracks found in ${activeCollection.title}", color = c.textSecondary, fontSize = 14.sp)
                                    }
                                }
                            }
                        } else {
                            item {
                                val titleText = when {
                                    searchQuery.isNotBlank() -> "${selectedOnlineSearchTab.label.uppercase(Locale.getDefault())} RESULTS"
                                    selectedOnlineSection == OnlineLibrarySection.HISTORY -> "ONLINE HISTORY (${onlineHistorySongs.size}/100)"
                                    selectedOnlineSection == OnlineLibrarySection.FAVORITES -> "ONLINE FAVORITES (${onlineFavoriteSongs.size})"
                                    selectedOnlineVibe.supportsWindow -> {
                                        val langTag = if (selectedOnlineLanguage == OnlineLanguage.ALL) "INDIA" else selectedOnlineLanguage.shortLabel.uppercase(Locale.getDefault())
                                        "${selectedOnlineWindow.subtitleLabel.uppercase(Locale.getDefault())} ${selectedOnlineVibe.label.uppercase(Locale.getDefault())} · $langTag"
                                    }
                                    else -> {
                                        val langTag = if (selectedOnlineLanguage == OnlineLanguage.ALL) "" else " · ${selectedOnlineLanguage.shortLabel.uppercase(Locale.getDefault())}"
                                        "${selectedOnlineVibe.label.uppercase(Locale.getDefault())}$langTag"
                                    }
                                }
                                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        when {
                                            selectedOnlineSection == OnlineLibrarySection.HISTORY -> Icon(
                                                Icons.Rounded.History,
                                                contentDescription = null,
                                                tint = c.accentBlue,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            selectedOnlineSection == OnlineLibrarySection.FAVORITES -> Icon(
                                                Icons.Rounded.Favorite,
                                                contentDescription = null,
                                                tint = Color(0xFFFF4D6D),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            else -> OnlineSourceBrandIcon(selectedOnlineSource, size = 18.dp)
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            titleText,
                                            color = c.textPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.8.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (loadingNow) {
                                            Spacer(Modifier.width(8.dp))
                                            CircularProgressIndicator(color = c.accentBlue, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                        }
                                        if (!showingCollections && visibleSongs.isNotEmpty()) {
                                            if (selectedOnlineSection == OnlineLibrarySection.HISTORY && searchQuery.isBlank()) {
                                                TextButton(
                                                    onClick = {
                                                        appPreferences.clearOnlinePlayedHistory()
                                                        onlineHistorySongs = emptyList()
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text("Clear", color = c.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                            TextButton(
                                                onClick = { playSongForce(visibleSongs.first(), visibleSongs) },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(2.dp))
                                                Text("Play", color = c.accentBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                            TextButton(
                                                onClick = {
                                                    val shuffled = visibleSongs.shuffled()
                                                    playSongForce(shuffled.first(), shuffled)
                                                },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (showingCollections) {
                            items(onlineCollections, key = { "col_${it.source.id}_${it.id}" }) { col ->
                                OnlineCollectionRow(
                                    collection = col,
                                    onClick = { selectedOnlineCollection = col }
                                )
                            }
                        } else {
                            items(
                                count = visibleSongs.size,
                                key = { idx -> "online_${visibleSongs[idx].uri}_$idx" }
                            ) { idx ->
                                val song = visibleSongs[idx]
                                val isCurrent = currentlyPlaying?.uri == song.uri
                                val playRev = appPreferences.lastProgressUpdate.longValue
                                val playCount = remember(song.uri, playRev) {
                                    appPreferences.getPlayCount(song.uri.toString())
                                }
                                val sourceBadge = if (showingPersonalOnlineTab) {
                                    if (com.example.ymediaplayer.data.online.JioSaavnClient.isJioSaavnUri(song.uri)) "JioSaavn" else "YT Music"
                                } else null
                                val historyBadge = if (showingPersonalOnlineTab && selectedOnlineSection == OnlineLibrarySection.HISTORY) {
                                    val countText = if (playCount > 0) {
                                        if (playCount == 1) "Played 1 time" else "Played $playCount times"
                                    } else null
                                    listOfNotNull(sourceBadge, countText).joinToString(" · ")
                                } else {
                                    sourceBadge
                                }
                                MusicListItem(
                                    song = song,
                                    isCurrentlyPlaying = isCurrent,
                                    isPlaying = isPlaying && isCurrent,
                                    isFavorite = isSongFavorite(song),
                                    playCountBadge = historyBadge,
                                    rank = if (showRanked) idx + 1 else null,
                                    onFavoriteToggle = { toggleSongFavorite(song) },
                                    onLongClick = { onlineSongForOptions = song },
                                    onMoreClick = { onlineSongForOptions = song },
                                    onClick = {
                                        if (!isCurrent) playSongForce(song, visibleSongs) else MusicService.togglePlayPause()
                                    }
                                )
                            }
                        }
                    }
                }
            } else if (allSongs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                        Icon(Icons.Rounded.MusicOff, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(64.dp))
                        Spacer(Modifier.height(16.dp))
                        Text(if (hasMediaPermission) "No Music Files Found" else "Audio Access Needed", color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (hasMediaPermission) "Add audio files to your device storage to start listening" else "Allow audio access to browse and play music on this device",
                            color = c.textSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        if (!hasMediaPermission) {
                            Spacer(Modifier.height(20.dp))
                            Button(
                                onClick = onRequestPermission,
                                colors = ButtonDefaults.buttonColors(containerColor = c.accentBlue, contentColor = c.onAccent)
                            ) {
                                Text("Allow Access")
                            }
                        }
                    }
                }
            } else if (selectedArtist != null) {
                // ─── ARTIST DETAIL VIEW ──────────────────────────────────────
                val artistSongs = artistsMap[selectedArtist] ?: emptyList()
                val firstArt = artistSongs.firstOrNull()?.albumArtUri
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = if (currentlyPlaying != null) 210.dp else 120.dp)
                ) {
                    item {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp, horizontal = 20.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(96.dp)
                                    .shadow(if (c.isMatte && c.isDark) 0.dp else 12.dp, CircleShape, ambientColor = c.accentBlue.copy(0.4f), spotColor = c.accentBlue.copy(0.5f))
                                    .clip(CircleShape)
                                    .background((if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.cardBg) else Brush.verticalGradient(listOf(c.cardBgElevated, c.cardBg))))
                                    .border(2.dp, Brush.verticalGradient(listOf(c.accentBlue, c.cardBorderHighlight)), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(model = firstArt, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                if (firstArt == null) {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(44.dp))
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(selectedArtist!!, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.textPrimary, textAlign = TextAlign.Center)
                            Text("${artistSongs.size} Songs · ${formatTotalDuration(artistSongs)}", fontSize = 13.sp, color = c.textSecondary)
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = { artistSongs.firstOrNull()?.let { playSongForce(it, artistSongs) } },
                                    colors = ButtonDefaults.buttonColors(containerColor = c.accentBlue, contentColor = c.onAccent),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.shadow(if (c.isMatte && c.isDark) 0.dp else 6.dp, RoundedCornerShape(14.dp), ambientColor = c.accentBlue, spotColor = c.accentBlue)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Play All", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val shuffled = artistSongs.shuffled()
                                        MusicService.setShuffleEnabled(true)
                                        shuffled.firstOrNull()?.let { playSongForce(it, shuffled) }
                                    },
                                    border = BorderStroke(1.2.dp, c.cardBorderHighlight),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = c.textPrimary)
                                ) {
                                    Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Shuffle")
                                }
                            }
                        }
                    }
                    items(artistSongs, key = { "art_${it.id}" }) { song ->
                        val isCurrent = currentlyPlaying?.id == song.id
                        val isFav = favorites.contains(song.uri.toString())
                        MusicListItem(
                            song = song,
                            isCurrentlyPlaying = isCurrent,
                            isPlaying = isPlaying && isCurrent,
                            isFavorite = isFav,
                            onFavoriteToggle = {
                                appPreferences.toggleMusicFavorite(song.uri.toString())
                                favorites = appPreferences.getMusicFavorites()
                            },
                            onClick = {
                                if (!isCurrent) playSongForce(song, artistSongs)
                                else MusicService.togglePlayPause()
                            }
                        )
                    }
                }
            } else if (selectedAlbum != null) {
                // ─── ALBUM DETAIL VIEW ───────────────────────────────────────
                val albumSongs = albumsMap[selectedAlbum] ?: emptyList()
                val firstSong = albumSongs.firstOrNull()
                val albumTitle = firstSong?.album ?: "Album"
                val artistName = firstSong?.artist ?: "Artist"
                val albumArt = firstSong?.albumArtUri
                val albumShape = RoundedCornerShape(20.dp)

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = if (currentlyPlaying != null) 210.dp else 120.dp)
                ) {
                    item {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp, horizontal = 20.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(140.dp)
                                    .shadow(if (c.isMatte && c.isDark) 0.dp else 16.dp, albumShape, ambientColor = Color.Black.copy(0.7f), spotColor = c.cardShadowColor)
                                    .clip(albumShape)
                                    .background(c.cardBg)
                                    .border(1.4.dp, (if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.glassBorder) else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))), albumShape)
                            ) {
                                MusicAlbumArtImage(artUri = albumArt, iconSize = 56.dp, modifier = Modifier.fillMaxSize())
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(albumTitle, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.textPrimary, textAlign = TextAlign.Center)
                            Text("$artistName · ${albumSongs.size} Tracks", fontSize = 13.sp, color = c.textSecondary)
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = { albumSongs.firstOrNull()?.let { playSongForce(it, albumSongs) } },
                                    colors = ButtonDefaults.buttonColors(containerColor = c.accentBlue, contentColor = c.onAccent),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.shadow(if (c.isMatte && c.isDark) 0.dp else 6.dp, RoundedCornerShape(14.dp), ambientColor = c.accentBlue, spotColor = c.accentBlue)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Play All", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val shuffled = albumSongs.shuffled()
                                        MusicService.setShuffleEnabled(true)
                                        shuffled.firstOrNull()?.let { playSongForce(it, shuffled) }
                                    },
                                    border = BorderStroke(1.2.dp, c.cardBorderHighlight),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = c.textPrimary)
                                ) {
                                    Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Shuffle")
                                }
                            }
                        }
                    }
                    items(albumSongs, key = { "alb_${it.id}" }) { song ->
                        val isCurrent = currentlyPlaying?.id == song.id
                        val isFav = favorites.contains(song.uri.toString())
                        MusicListItem(
                            song = song,
                            isCurrentlyPlaying = isCurrent,
                            isPlaying = isPlaying && isCurrent,
                            isFavorite = isFav,
                            onFavoriteToggle = {
                                appPreferences.toggleMusicFavorite(song.uri.toString())
                                favorites = appPreferences.getMusicFavorites()
                            },
                            onLongClick = { songForContextMenu = song },
                            onMoreClick = { songForContextMenu = song },
                            onClick = {
                                if (!isCurrent) playSongForce(song, albumSongs)
                                else MusicService.togglePlayPause()
                            }
                        )
                    }
                }
            } else if (searchQuery.isNotBlank()) {
                // ─── INSTANT SEARCH RESULTS VIEW ─────────────────────────────
                val totalResults = searchMatchingSongs.size + searchMatchingArtists.size + searchMatchingAlbums.size
                if (totalResults == 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = if (currentlyPlaying != null) 175.dp else 120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(32.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(c.cardBgElevated)
                                    .border(1.2.dp, c.glassBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.SearchOff, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(36.dp))
                            }
                            Spacer(Modifier.height(16.dp))
                            Text(
                                "No results for \"$searchQuery\"",
                                color = c.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Check your spelling or try searching for another track, artist, or album",
                                color = c.textSecondary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(20.dp))
                            Button(
                                onClick = {
                                    searchQuery = ""
                                    isSearching = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.accentBlue, contentColor = c.onAccent),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Clear Search", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = offlineSearchListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = if (currentlyPlaying != null) 210.dp else 120.dp)
                    ) {
                        // Header summary + Play / Shuffle actions
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(
                                            "Search Results",
                                            color = c.textPrimary,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "${searchMatchingSongs.size} tracks · ${searchMatchingArtists.size} artists · ${searchMatchingAlbums.size} albums",
                                            color = c.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    if (searchMatchingSongs.isNotEmpty()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    searchMatchingSongs.firstOrNull()?.let { playSongForce(it) }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = c.accentBlue, contentColor = c.onAccent),
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.height(34.dp)
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Play", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    searchMatchingSongs.shuffled().firstOrNull()?.let { playSongForce(it) }
                                                },
                                                border = BorderStroke(1.dp, c.accentBlue.copy(0.4f)),
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = c.accentBlue),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.height(34.dp)
                                            ) {
                                                Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Shuffle", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 1. Matching Artists Section (Horizontal Shelf)
                        if (searchMatchingArtists.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "ARTISTS (${searchMatchingArtists.size})",
                                    color = c.accentBlue,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                )
                            }
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(searchMatchingArtists, key = { "srch_art_${it.first}" }) { (artistName, songs) ->
                                        val firstArt = songs.firstOrNull()?.albumArtUri
                                        val cardShape = RoundedCornerShape(16.dp)
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .width(100.dp)
                                                .shadow(if (c.isMatte && c.isDark) 0.dp else 4.dp, cardShape, ambientColor = c.cardShadowColor, spotColor = c.cardShadowColor)
                                                .clip(cardShape)
                                                .background((if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.cardBg) else Brush.verticalGradient(listOf(c.cardBgElevated, c.cardBg))))
                                                .border(1.2.dp, (if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.glassBorder) else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))), cardShape)
                                                .clickable { selectedArtist = artistName }
                                                .padding(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .shadow(if (c.isMatte && c.isDark) 0.dp else 4.dp, CircleShape)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF141520))
                                                    .border(1.2.dp, c.cardBorderHighlight, CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                MusicAlbumArtImage(artUri = firstArt, iconSize = 28.dp, modifier = Modifier.fillMaxSize())
                                            }
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                artistName,
                                                color = c.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                            Text(
                                                "${songs.size} songs",
                                                color = c.textSecondary,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 2. Matching Albums Section (Horizontal Shelf)
                        if (searchMatchingAlbums.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "ALBUMS (${searchMatchingAlbums.size})",
                                    color = c.accentBlue,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                )
                            }
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(searchMatchingAlbums, key = { "srch_alb_${it.first}" }) { (albumId, songs) ->
                                        val firstSong = songs.firstOrNull()
                                        val albumTitle = firstSong?.album?.ifBlank { "Unknown Album" } ?: "Unknown Album"
                                        val artistName = firstSong?.artist?.ifBlank { "Unknown Artist" } ?: "Unknown Artist"
                                        val cardShape = RoundedCornerShape(16.dp)
                                        Column(
                                            modifier = Modifier
                                                .width(130.dp)
                                                .shadow(if (c.isMatte && c.isDark) 0.dp else 4.dp, cardShape, ambientColor = c.cardShadowColor, spotColor = c.cardShadowColor)
                                                .clip(cardShape)
                                                .background((if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.cardBg) else Brush.verticalGradient(listOf(c.cardBgElevated, c.cardBg))))
                                                .border(1.2.dp, (if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.glassBorder) else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))), cardShape)
                                                .clickable { selectedAlbum = albumId }
                                                .padding(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(1f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color(0xFF141520)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                MusicAlbumArtImage(artUri = firstSong?.albumArtUri, iconSize = 36.dp, modifier = Modifier.fillMaxSize())
                                            }
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                albumTitle,
                                                color = c.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                artistName,
                                                color = c.textSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "${songs.size} tracks",
                                                color = c.accentBlue,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 3. Matching Songs Section (Vertical List)
                        if (searchMatchingSongs.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "SONGS (${searchMatchingSongs.size})",
                                    color = c.accentBlue,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                )
                            }
                            items(searchMatchingSongs, key = { "srch_song_${it.id}" }) { song ->
                                val isCurrent = currentlyPlaying?.id == song.id
                                val isFav = favorites.contains(song.uri.toString())
                                MusicListItem(
                                    song = song,
                                    isCurrentlyPlaying = isCurrent,
                                    isPlaying = isPlaying && isCurrent,
                                    isFavorite = isFav,
                                    onFavoriteToggle = {
                                        appPreferences.toggleMusicFavorite(song.uri.toString())
                                        favorites = appPreferences.getMusicFavorites()
                                    },
                                    onLongClick = { songForContextMenu = song },
                                    onMoreClick = { songForContextMenu = song },
                                    onClick = {
                                        if (!isCurrent) playSongForce(song, searchMatchingSongs)
                                        else MusicService.togglePlayPause()
                                    }
                                )
                            }
                        }
                    }
                }
            } else when (selectedCategory) {
                // ─── 1. EXPLORE (ONLINE STREAMING HOME FEED) ─────────────────
                "Explore" -> {
                    LazyColumn(
                        state = exploreListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = if (currentlyPlaying != null) 210.dp else 120.dp)
                    ) {
                        item(key = "music_explore_top_anchor") { Spacer(Modifier.height(1.dp)) }
                        // Hero "FEATURED PICK" Auto-Selected Music Card
                        item {
                            val featured = randomFeaturedSong ?: effectiveSongs.firstOrNull()
                            if (featured != null) {
                                FeaturedPickHeroCard(
                                    song = featured,
                                    isCurrentSong = currentlyPlaying?.id == featured.id,
                                    isPlaying = isPlaying && currentlyPlaying?.id == featured.id,
                                    onPlayToggle = {
                                        if (currentlyPlaying?.id == featured.id) {
                                            MusicService.togglePlayPause()
                                        } else {
                                            playSongForce(featured)
                                        }
                                    },
                                    onReroll = {
                                        val candidates = effectiveSongs.filter { it.id != featured.id }
                                        if (candidates.isNotEmpty()) {
                                            randomFeaturedSong = candidates.random()
                                        }
                                    },
                                    onClick = {
                                        if (currentlyPlaying?.id == featured.id) {
                                            showFullScreenPlayer = true
                                        } else {
                                            playSongForce(featured)
                                        }
                                    },
                                    onShuffleAll = {
                                        if (effectiveSongs.isNotEmpty()) {
                                            playSongForce(effectiveSongs.random())
                                        }
                                    },
                                    totalCount = effectiveSongs.size
                                )
                            }
                        }

                        // Shelf: RECENTLY PLAYED
                        if (recentlyPlayedSongs.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.History, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("RECENTLY PLAYED", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textSecondary, letterSpacing = 1.sp)
                                    }
                                    Text(
                                        "See all (${recentlyPlayedSongs.size})",
                                        color = c.accentBlue,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable {
                                            selectedCategory = "Recent"
                                        }.padding(4.dp)
                                    )
                                }
                            }
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(recentlyPlayedSongs.take(15), key = { "rec_play_${it.id}" }) { song ->
                                        RecentlyPlayedMusicCard(
                                            song = song,
                                            isCurrent = currentlyPlaying?.id == song.id,
                                            isPlaying = isPlaying && currentlyPlaying?.id == song.id,
                                            onClick = {
                                                if (currentlyPlaying?.id == song.id) {
                                                    MusicService.togglePlayPause()
                                                } else {
                                                    playSongForce(song, recentlyPlayedSongs)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                            item { Spacer(Modifier.height(14.dp)) }
                        }

                        // Shelf: POPULAR ARTISTS immediately follows Recently Played.
                        if (topArtists.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Person, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("POPULAR ARTISTS", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textSecondary, letterSpacing = 1.sp)
                                    }
                                    Text(
                                        "See all",
                                        color = c.accentBlue,
                                        fontSize = 12.sp,
                                        modifier = Modifier.clickable { selectedCategory = "Artists" }.padding(4.dp)
                                    )
                                }
                            }
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    items(topArtists.take(8), key = { "popular_artist_${it.first}" }) { (name, songs) ->
                                        OnlineArtistCard(
                                            name = name,
                                            songs = songs,
                                            offlineAvatar = cachedArtistAvatars[name],
                                            onClick = { selectedArtist = name }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                            }
                        }

                        // Full on-device library with independent filters and sorting.
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text("ALL MUSIC ON DEVICE", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textSecondary, letterSpacing = 0.8.sp)
                                        Text("${allMusicDeviceSongs.size} tracks", fontSize = 11.sp, color = c.textSecondary)
                                    }
                                }
                                IconButton(
                                    onClick = { allMusicDeviceSongs.randomOrNull()?.let { playSongForce(it, allMusicDeviceSongs) } },
                                    enabled = allMusicDeviceSongs.isNotEmpty(),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle device music", tint = c.accentBlue)
                                }
                                AllMusicSortMenuButton(sortOrder = sortOrder, onSort = { sortOrder = it })
                            }
                        }
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(allMusicFilterOptions, key = { it.first }) { (filter, label) ->
                                    val selected = allMusicFilter == filter
                                    val shape = RoundedCornerShape(16.dp)
                                    Row(
                                        modifier = Modifier
                                            .clip(shape)
                                            .background(if (selected) c.accentBlue else c.cardBg)
                                            .border(1.dp, if (selected) c.accentBlue else c.glassBorder, shape)
                                            .clickable { allMusicFilter = filter }
                                            .padding(horizontal = 13.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            label,
                                            color = if (selected) c.onAccent else c.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                        if (allMusicDeviceSongs.isEmpty()) {
                            item {
                                Text(
                                    "No tracks in this filter",
                                    color = c.textSecondary,
                                    fontSize = 13.sp,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)
                                )
                            }
                        } else {
                            itemsIndexed(allMusicDeviceSongs, key = { _, song -> "device_music_${song.id}" }) { index, song ->
                                val isCurrent = currentlyPlaying?.id == song.id
                                MusicListItem(
                                    song = song,
                                    isCurrentlyPlaying = isCurrent,
                                    isPlaying = isPlaying && isCurrent,
                                    isFavorite = favorites.contains(song.uri.toString()),
                                    onFavoriteToggle = {
                                        appPreferences.toggleMusicFavorite(song.uri.toString())
                                        favorites = appPreferences.getMusicFavorites()
                                    },
                                    onLongClick = { songForContextMenu = song },
                                    onMoreClick = { songForContextMenu = song },
                                    showDivider = index < allMusicDeviceSongs.lastIndex,
                                    onClick = {
                                        if (!isCurrent) playSongForce(song, allMusicDeviceSongs)
                                        else MusicService.togglePlayPause()
                                    }
                                )
                            }
                        }
                        item { Spacer(Modifier.height(14.dp)) }

                        // Shelf: QUICK PICKS (3 songs stacked in horizontal pages)
                        if (quickPicks.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.FlashOn, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("QUICK PICKS", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textSecondary, letterSpacing = 1.sp)
                                    }
                                    Text(
                                        "Play mix",
                                        color = c.accentBlue,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable {
                                            quickPicks.firstOrNull()?.let { playSongForce(it) }
                                        }.padding(4.dp)
                                    )
                                }
                            }
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val columns = quickPicks.chunked(3)
                                    items(columns) { colSongs ->
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            colSongs.forEach { song ->
                                                val isCurrent = currentlyPlaying?.id == song.id
                                                QuickPickItem(
                                                    song = song,
                                                    isCurrent = isCurrent,
                                                    isPlaying = isPlaying && isCurrent,
                                                    onClick = {
                                                        if (!isCurrent) playSongForce(song)
                                                        else MusicService.togglePlayPause()
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                            }
                        }

                        // Shelf: FEATURED ALBUMS (Square vinyl covers)
                        if (featuredAlbums.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Album, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("FEATURED ALBUMS", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textSecondary, letterSpacing = 1.sp)
                                    }
                                    Text(
                                        "See all",
                                        color = c.accentBlue,
                                        fontSize = 12.sp,
                                        modifier = Modifier.clickable { selectedCategory = "Albums" }.padding(4.dp)
                                    )
                                }
                            }
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    items(featuredAlbums.take(8)) { (albumId, songs) ->
                                        OnlineAlbumCard(songs = songs, onClick = { selectedAlbum = albumId })
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                            }
                        }

                        // Shelf: MOST PLAYED TRACKS (Play count analytics shelf)
                        if (mostPlayedSongs.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.TrendingUp, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("MOST PLAYED", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textSecondary, letterSpacing = 1.sp)
                                }
                            }
                            items(mostPlayedSongs.take(6), key = { "top_played_${it.id}" }) { song ->
                                val isCurrent = currentlyPlaying?.id == song.id
                                val isFav = favorites.contains(song.uri.toString())
                                val count = appPreferences.getPlayCount(song.uri.toString())
                                MusicListItem(
                                    song = song,
                                    isCurrentlyPlaying = isCurrent,
                                    isPlaying = isPlaying && isCurrent,
                                    isFavorite = isFav,
                                    playCountBadge = if (count > 0) "$count plays" else null,
                                    onFavoriteToggle = {
                                        appPreferences.toggleMusicFavorite(song.uri.toString())
                                        favorites = appPreferences.getMusicFavorites()
                                    },
                                    onLongClick = { songForContextMenu = song },
                                    onMoreClick = { songForContextMenu = song },
                                    onClick = {
                                        if (!isCurrent) playSongForce(song, mostPlayedSongs)
                                        else MusicService.togglePlayPause()
                                    }
                                )
                            }
                            item { Spacer(Modifier.height(14.dp)) }
                        }

                        // Shelf: RECENTLY ADDED TRACKS
                        if (recentlyAddedSongs.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("RECENTLY ADDED", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textSecondary, letterSpacing = 1.sp)
                                }
                            }
                            items(recentlyAddedSongs, key = { "recent_${it.id}" }) { song ->
                                val isCurrent = currentlyPlaying?.id == song.id
                                val isFav = favorites.contains(song.uri.toString())
                                MusicListItem(
                                    song = song,
                                    isCurrentlyPlaying = isCurrent,
                                    isPlaying = isPlaying && isCurrent,
                                    isFavorite = isFav,
                                    onFavoriteToggle = {
                                        appPreferences.toggleMusicFavorite(song.uri.toString())
                                        favorites = appPreferences.getMusicFavorites()
                                    },
                                    onLongClick = { songForContextMenu = song },
                                    onMoreClick = { songForContextMenu = song },
                                    onClick = {
                                        if (!isCurrent) playSongForce(song, recentlyAddedSongs)
                                        else MusicService.togglePlayPause()
                                    }
                                )
                            }
                        }
                    }
                }

                // ─── 1.5 RECENT (RECENTLY PLAYED SONGS) ─────────────────────
                "Recent" -> {
                    LazyColumn(
                        state = recentListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = if (currentlyPlaying != null) 210.dp else 120.dp)
                    ) {
                        item {
                            val heroShape = RoundedCornerShape(22.dp)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .shadow(elevation = if (c.isMatte && c.isDark) 0.dp else 8.dp, shape = heroShape, ambientColor = c.accentBlue.copy(0.3f), spotColor = c.accentBlue.copy(0.4f))
                                    .clip(heroShape)
                                    .background(Brush.linearGradient(listOf(c.accentBlue.copy(0.45f), c.cardBgElevated, c.cardBg)))
                                    .border(1.4.dp, (if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.glassBorder) else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))), heroShape)
                                    .padding(18.dp)
                            ) {
                                Column {
                                    Icon(Icons.Rounded.History, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(32.dp))
                                    Spacer(Modifier.height(8.dp))
                                    Text("Recently Played", color = c.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    Text("${recentlyPlayedSongs.size} tracks played recently", color = c.textSecondary, fontSize = 12.sp)
                                    Spacer(Modifier.height(14.dp))
                                    if (recentlyPlayedSongs.isNotEmpty()) {
                                        Button(
                                            onClick = { playSongForce(recentlyPlayedSongs.first()) },
                                            colors = ButtonDefaults.buttonColors(containerColor = c.accentBlue, contentColor = c.onAccent),
                                            shape = RoundedCornerShape(14.dp)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Play Most Recent", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                        if (recentlyPlayedSongs.isEmpty()) {
                            item {
                                Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                                    Text("No recently played songs yet. Start listening to tracks to see them here.", color = c.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
                                }
                            }
                        } else {
                            val playRev = appPreferences.lastProgressUpdate.longValue
                            items(filteredSongs, key = { "recent_cat_${it.id}" }) { song ->
                                val isCurrent = currentlyPlaying?.id == song.id
                                val isFav = favorites.contains(song.uri.toString())
                                val playCount = remember(song.uri, playRev) {
                                    appPreferences.getPlayCount(song.uri.toString())
                                }
                                val playLabel = if (playCount > 0) {
                                    if (playCount == 1) "Played 1 time" else "Played $playCount times"
                                } else null
                                MusicListItem(
                                    song = song,
                                    isCurrentlyPlaying = isCurrent,
                                    isPlaying = isPlaying && isCurrent,
                                    isFavorite = isFav,
                                    playCountBadge = playLabel,
                                    onFavoriteToggle = {
                                        appPreferences.toggleMusicFavorite(song.uri.toString())
                                        favorites = appPreferences.getMusicFavorites()
                                    },
                                    onLongClick = { songForContextMenu = song },
                                    onMoreClick = { songForContextMenu = song },
                                    onClick = {
                                        if (!isCurrent) playSongForce(song, filteredSongs)
                                        else MusicService.togglePlayPause()
                                    }
                                )
                            }
                        }
                    }
                }

                // ─── 2. TRACKS / RECORDINGS / RINGTONES (FILTERED VIEW) ──────
                "Tracks", "Recordings", "Ringtones" -> {
                    val catListState = when (selectedCategory) {
                        "Recordings" -> recordingsListState
                        "Ringtones" -> ringtonesListState
                        else -> tracksListState
                    }
                    LazyColumn(
                        state = catListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = if (currentlyPlaying != null) 210.dp else 120.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(c.accentBlue.copy(0.18f))
                                        .border(1.dp, c.accentBlue.copy(0.35f), RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (filteredSongs.isNotEmpty()) playSongForce(filteredSongs.random())
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Shuffle All", color = c.accentBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("${filteredSongs.size} tracks", color = c.textSecondary, fontSize = 12.sp)
                                    Box {
                                        IconButton(
                                            onClick = { showSortMenu = true },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.Sort,
                                                contentDescription = "Sort Tracks",
                                                tint = c.textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = showSortMenu,
                                            onDismissRequest = { showSortMenu = false },
                                            containerColor = Color.Transparent,
            modifier = Modifier.premiumGlass()
                                                .border(1.dp, c.glassBorder, RoundedCornerShape(14.dp))
                                                .shadow(if (c.isMatte && c.isDark) 0.dp else 12.dp, RoundedCornerShape(14.dp))
                                        ) {
                                            Text(
                                                "SORT TRACKS",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = c.textSecondary,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                            )
                                            HorizontalDivider(color = c.glassBorder)
                                            listOf(
                                                "TITLE" to ("Title (A to Z)" to Icons.Rounded.SortByAlpha),
                                                "TITLE_DESC" to ("Title (Z to A)" to Icons.Rounded.SortByAlpha),
                                                "ARTIST" to ("Artist (A to Z)" to Icons.Rounded.Person),
                                                "DATE" to ("Date Added (Newest)" to Icons.Rounded.Schedule),
                                                "DATE_ASC" to ("Date Added (Oldest)" to Icons.Rounded.Schedule),
                                                "DURATION" to ("Duration (Longest)" to Icons.Rounded.Schedule),
                                                "DURATION_ASC" to ("Duration (Shortest)" to Icons.Rounded.Schedule),
                                                "SIZE" to ("Size (Largest)" to Icons.Rounded.Storage)
                                            ).forEach { (order, pair) ->
                                                val (label, icon) = pair
                                                val isSelected = sortOrder == order
                                                DropdownMenuItem(
                                                    leadingIcon = {
                                                        Icon(
                                                            icon,
                                                            contentDescription = null,
                                                            tint = if (isSelected) c.accentBlue else c.textSecondary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    },
                                                    text = {
                                                        Text(
                                                            label,
                                                            color = if (isSelected) c.accentBlue else c.textPrimary,
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                            fontSize = 14.sp
                                                        )
                                                    },
                                                    trailingIcon = {
                                                        if (isSelected) {
                                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(18.dp))
                                                        }
                                                    },
                                                    onClick = {
                                                        sortOrder = order
                                                        showSortMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                            items(filteredSongs, key = { it.id }) { song ->
                                val isCurrent = currentlyPlaying?.id == song.id
                                val isFav = favorites.contains(song.uri.toString())
                                MusicListItem(
                                    song = song,
                                    isCurrentlyPlaying = isCurrent,
                                    isPlaying = isPlaying && isCurrent,
                                    isFavorite = isFav,
                                    onFavoriteToggle = {
                                        appPreferences.toggleMusicFavorite(song.uri.toString())
                                        favorites = appPreferences.getMusicFavorites()
                                    },
                                    onLongClick = { songForContextMenu = song },
                                    onMoreClick = { songForContextMenu = song },
                                    onClick = {
                                        if (!isCurrent) playSongForce(song, filteredSongs)
                                        else MusicService.togglePlayPause()
                                    }
                            )
                        }
                    }
                }

                // ─── 3. ARTISTS (CATALOG GALLERY) ────────────────────────────
                "Artists" -> {
                    LazyColumn(
                        state = artistsListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        item {
                            Text(
                                "ALL ARTISTS (${topArtists.size})",
                                color = c.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                        items(topArtists, key = { "all_art_${it.first}" }) { (name, songs) ->
                            val firstArt = songs.firstOrNull()?.albumArtUri
                            val rowShape = RoundedCornerShape(16.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 5.dp)
                                    .shadow(elevation = if (c.isMatte && c.isDark) 0.dp else 4.dp, shape = rowShape, ambientColor = c.cardShadowColor, spotColor = c.cardShadowColor)
                                    .clip(rowShape)
                                    .background((if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.cardBg) else Brush.verticalGradient(listOf(c.cardBgElevated, c.cardBg))))
                                    .border(1.2.dp, (if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.glassBorder) else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))), rowShape)
                                    .clickable { selectedArtist = name }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .shadow(if (c.isMatte && c.isDark) 0.dp else 4.dp, CircleShape)
                                        .clip(CircleShape)
                                        .background(Color(0xFF141520))
                                        .border(1.4.dp, c.cardBorderHighlight, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(model = firstArt, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    if (firstArt == null) {
                                        Icon(Icons.Rounded.Person, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(28.dp))
                                    }
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(name, color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${songs.size} songs", color = c.textSecondary, fontSize = 12.sp)
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
                            }
                        }
                        item { Spacer(Modifier.height(if (currentlyPlaying != null) 160.dp else 100.dp)) }
                    }
                }

                // ─── 4. ALBUMS (2-COLUMN GRID GALLERY) ───────────────────────
                "Albums" -> {
                    LazyColumn(
                        state = albumsListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        item {
                            Text(
                                "ALL ALBUMS (${featuredAlbums.size})",
                                color = c.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                            )
                        }
                        val chunkedAlbums = featuredAlbums.chunked(2)
                        items(chunkedAlbums, key = { "chunk_alb_${it.first().first}" }) { rowAlbums ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowAlbums.forEach { (albumId, songs) ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        OnlineAlbumCard(songs = songs, onClick = { selectedAlbum = albumId })
                                    }
                                }
                                if (rowAlbums.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                        item { Spacer(Modifier.height(if (currentlyPlaying != null) 160.dp else 100.dp)) }
                    }
                }

                // ─── 5. FAVORITES (LIKED SONGS HERO FEED) ────────────────────
                "Favorites" -> {
                    val favSongs = allSongs.filter { favorites.contains(it.uri.toString()) }
                    LazyColumn(
                        state = favoritesListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = if (currentlyPlaying != null) 210.dp else 120.dp)
                    ) {
                        item {
                            val heroShape = RoundedCornerShape(22.dp)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .shadow(elevation = if (c.isMatte && c.isDark) 0.dp else 8.dp, shape = heroShape, ambientColor = Color(0xFFFF4D6D).copy(0.3f), spotColor = Color(0xFFFF4D6D).copy(0.4f))
                                    .clip(heroShape)
                                    .background(Brush.linearGradient(listOf(Color(0xFFFF4D6D).copy(0.45f), c.cardBgElevated, c.cardBg)))
                                    .border(1.4.dp, (if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.glassBorder) else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))), heroShape)
                                    .padding(18.dp)
                            ) {
                                Column {
                                    Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Color(0xFFFF4D6D), modifier = Modifier.size(32.dp))
                                    Spacer(Modifier.height(8.dp))
                                    Text("Liked Songs", color = c.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    Text("${favSongs.size} favorites saved on device", color = c.textSecondary, fontSize = 12.sp)
                                    Spacer(Modifier.height(14.dp))
                                    if (favSongs.isNotEmpty()) {
                                        Button(
                                            onClick = { playSongForce(favSongs.random()) },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF4D6D), contentColor = Color.White),
                                            shape = RoundedCornerShape(14.dp)
                                        ) {
                                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Shuffle Favorites", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                        if (favSongs.isEmpty()) {
                            item {
                                Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                                    Text("No favorite songs yet. Tap the heart icon on any song to add it here.", color = c.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
                                }
                            }
                        } else {
                            items(favSongs, key = { "fav_${it.id}" }) { song ->
                                val isCurrent = currentlyPlaying?.id == song.id
                                MusicListItem(
                                    song = song,
                                    isCurrentlyPlaying = isCurrent,
                                    isPlaying = isPlaying && isCurrent,
                                    isFavorite = true,
                                    onFavoriteToggle = {
                                        appPreferences.toggleMusicFavorite(song.uri.toString())
                                        favorites = appPreferences.getMusicFavorites()
                                    },
                                    onLongClick = { songForContextMenu = song },
                                    onMoreClick = { songForContextMenu = song },
                                    onClick = {
                                        if (!isCurrent) playSongForce(song, favSongs)
                                        else MusicService.togglePlayPause()
                                    }
                                )
                            }
                        }
                    }
                }

                // ─── 6. PLAYLISTS (CUSTOM USER PLAYLISTS) ────────────────────
                "Playlists" -> {
                    if (selectedPlaylist == null) {
                        LazyColumn(
                            state = playlistsListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = if (currentlyPlaying != null) 210.dp else 120.dp)
                        ) {
                            item {
                                val heroShape = RoundedCornerShape(22.dp)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                        .shadow(elevation = if (c.isMatte && c.isDark) 0.dp else 8.dp, shape = heroShape, ambientColor = c.accentBlue.copy(0.3f), spotColor = c.accentBlue.copy(0.4f))
                                        .clip(heroShape)
                                        .background(Brush.linearGradient(listOf(c.accentBlue.copy(0.45f), c.cardBgElevated, c.cardBg)))
                                        .border(1.4.dp, (if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.glassBorder) else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))), heroShape)
                                        .padding(18.dp)
                                ) {
                                    Column {
                                        Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(32.dp))
                                        Spacer(Modifier.height(8.dp))
                                        Text("Playlists & Smart Mixes", color = c.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    Text("${playlists.size} custom playlists · 4 smart mixes", color = c.textSecondary, fontSize = 12.sp)
                                        Spacer(Modifier.height(14.dp))
                                        Button(
                                            onClick = { showCreatePlaylistDialog = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = c.accentBlue, contentColor = c.onAccent),
                                            shape = RoundedCornerShape(14.dp)
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("New Playlist", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            // Smart Mixes Carousel
                            item {
                                Text(
                                    "SMART MIXES",
                                    color = c.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                            }
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    item {
                                        SmartMixCard(
                                            title = "Favorites",
                                            subtitle = "${favorites.size} tracks",
                                            icon = Icons.Rounded.Favorite,
                                            gradient = listOf(Color(0xFFFF416C), Color(0xFFFF4B2B)),
                                            onClick = { selectedCategory = "Favorites" }
                                        )
                                    }
                                    item {
                                        SmartMixCard(
                                            title = "Recently Played",
                                            subtitle = "${recentlyPlayedSongs.size} tracks",
                                            icon = Icons.Rounded.History,
                                            gradient = listOf(Color(0xFF512DA8), Color(0xFF673AB7)),
                                            onClick = { selectedCategory = "Recent" }
                                        )
                                    }
                                    item {
                                        SmartMixCard(
                                            title = "Most Played",
                                            subtitle = "${mostPlayedSongs.size} tracks",
                                            icon = Icons.AutoMirrored.Rounded.TrendingUp,
                                            gradient = listOf(Color(0xFF00695C), Color(0xFF00897B)),
                                            onClick = { selectedCategory = "Explore" }
                                        )
                                    }
                                    item {
                                        SmartMixCard(
                                            title = "Recently Added",
                                            subtitle = "${recentlyAddedSongs.size} tracks",
                                            icon = Icons.Rounded.Schedule,
                                            gradient = listOf(Color(0xFF1565C0), Color(0xFF1E88E5)),
                                            onClick = { selectedCategory = "Explore" }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                            }

                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "YOUR PLAYLISTS (${playlists.size})",
                                        color = c.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp
                                    )
                                }
                            }

                            if (playlists.isEmpty()) {
                                item {
                                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                        Text("No custom playlists yet. Tap 'New Playlist' above to create one.", color = c.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
                                    }
                                }
                            } else {
                                items(playlists.keys.toList(), key = { "pl_$it" }) { plName ->
                                    val uris = playlists[plName] ?: emptyList()
                                    val plSongs = uris.mapNotNull { uriStr -> allSongs.find { it.uri.toString() == uriStr } }
                                    val itemShape = RoundedCornerShape(18.dp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 5.dp)
                                            .shadow(if (c.isMatte && c.isDark) 0.dp else 4.dp, itemShape, ambientColor = c.cardShadowColor, spotColor = c.cardShadowColor)
                                            .clip(itemShape)
                                            .background((if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.cardBg) else Brush.verticalGradient(listOf(c.cardBgElevated, c.cardBg))))
                                            .border(1.3.dp, (if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.glassBorder) else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))), itemShape)
                                            .clickable { selectedPlaylist = plName }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .shadow(if (c.isMatte && c.isDark) 0.dp else 4.dp, RoundedCornerShape(12.dp))
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(c.accentBlue.copy(0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (plSongs.isNotEmpty()) {
                                                MusicAlbumArtImage(artUri = plSongs.first().albumArtUri, iconSize = 22.dp, modifier = Modifier.fillMaxSize())
                                            } else {
                                                Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(24.dp))
                                            }
                                        }
                                        Spacer(Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(plName, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${plSongs.size} tracks", fontSize = 12.sp, color = c.textSecondary)
                                        }
                                        if (plSongs.isNotEmpty()) {
                                            IconButton(onClick = { playSongForce(plSongs.first(), plSongs) }) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = c.accentBlue)
                                            }
                                        }
                                        IconButton(onClick = {
                                            appPreferences.deletePlaylist(plName)
                                            playlists = appPreferences.getPlaylists()
                                        }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = c.textSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Sub-screen for active playlist drilldown
                        val currentPlName = selectedPlaylist!!
                        val uris = playlists[currentPlName] ?: emptyList()
                        val plSongs = uris.mapNotNull { uriStr -> allSongs.find { it.uri.toString() == uriStr } }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = if (currentlyPlaying != null) 210.dp else 120.dp)
                        ) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { selectedPlaylist = null }) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(currentPlName, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                                        Text("${plSongs.size} tracks", fontSize = 12.sp, color = c.textSecondary)
                                    }
                                    if (plSongs.isNotEmpty()) {
                                        IconButton(onClick = { MusicService.setShuffleEnabled(true); playSongForce(plSongs.random(), plSongs) }) {
                                            Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", tint = c.accentBlue)
                                        }
                                    }
                                }
                            }
                            if (plSongs.isEmpty()) {
                                item {
                                    Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                                        Text("This playlist is empty. Use the more options (⋮) on any song to add tracks.", color = c.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
                                    }
                                }
                            } else {
                                items(plSongs, key = { "pl_song_${it.id}" }) { song ->
                                    val isCurrent = currentlyPlaying?.id == song.id
                                    val isFav = favorites.contains(song.uri.toString())
                                    MusicListItem(
                                        song = song,
                                        isCurrentlyPlaying = isCurrent,
                                        isPlaying = isPlaying && isCurrent,
                                        isFavorite = isFav,
                                        onFavoriteToggle = {
                                            appPreferences.toggleMusicFavorite(song.uri.toString())
                                            favorites = appPreferences.getMusicFavorites()
                                        },
                                        onLongClick = { songForContextMenu = song },
                                        onMoreClick = { songForContextMenu = song },
                                        onClick = {
                                            if (!isCurrent) playSongForce(song, plSongs)
                                            else MusicService.togglePlayPause()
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

        // ─── Floating Mini Player ───────────────────────────────────────────
        val isMiniPlayerDismissed by remember { MusicService.isMiniPlayerDismissed }
        AnimatedVisibility(
            visible = showFloatingMiniPlayer && !isMiniPlayerDismissed && (currentlyPlaying != null || MusicService.nowPlayingTitle.value.isNotBlank()) && !showFullScreenPlayer,
            enter = fadeIn(animationSpec = tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = tween(220)),
            exit = fadeOut(animationSpec = tween(180)) + scaleOut(targetScale = 0.96f, animationSpec = tween(180)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 76.dp, start = 14.dp, end = 14.dp)
        ) {
            val liveSong = currentlyPlaying ?: MusicService.currentMusicItem.value
            val displayTitle = liveSong?.title ?: MusicService.nowPlayingTitle.value
            val displayArtist = liveSong?.artist ?: MusicService.nowPlayingArtist.value
            val displayArt = liveSong?.albumArtUri ?: MusicService.nowPlayingArtUri.value
            MusicMiniPlayerPill(
                title = displayTitle,
                artist = displayArtist,
                artUri = displayArt,
                isPlaying = isPlaying,
                onPlayPause = { MusicService.togglePlayPause() },
                onNext = playNext,
                onPrev = playPrev,
                onClose = {
                    currentlyPlaying = null
                    MusicService.stopAndDismiss()
                },
                onClick = {
                    view.performHaptic(HapticType.LIGHT)
                    if (currentlyPlaying == null && liveSong != null) {
                        currentlyPlaying = liveSong
                    }
                    showFullScreenPlayer = true
                }
            )
        }

        // ─── Full Screen Music Player ───────────────────────────────────────
        AnimatedVisibility(
            visible = showFullScreenPlayer,
            enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(340, easing = FastOutSlowInEasing)) + fadeIn(animationSpec = tween(280)),
            exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(280, easing = FastOutSlowInEasing)) + fadeOut(animationSpec = tween(200))
        ) {
            val activeSong = currentlyPlaying ?: MusicService.currentMusicItem.value
            activeSong?.let { song ->
                FullScreenMusicPlayer(
                    song = song,
                    isPlaying = isPlaying,
                    currentPosition = currentPosition,
                    duration = duration,
                    isShuffle = isShuffle,
                    repeatMode = repeatMode,
                    artworkStyle = artworkStyle,
                    sleepTimerSecondsRemaining = sleepTimerSecondsRemaining,
                    isFavorite = isSongFavorite(song),
                    onPlayPause = { MusicService.togglePlayPause() },
                    onPausePlayback = {
                        if (MusicService.isUsingFallbackEngine.value) MusicService.pauseMusic()
                        else mediaController?.pause()
                    },
                    onResumePlayback = {
                        if (MusicService.isUsingFallbackEngine.value) {
                            if (!MusicService.isMusicPlaying.value) MusicService.togglePlayPause()
                        } else {
                            mediaController?.play()
                        }
                    },
                    onSetPlaybackParameters = { speed, pitch ->
                        MusicService.setPlaybackParameters(speed, pitch)
                    },
                    onNext = playNext,
                    onPrev = playPrev,
                    onSeek = { MusicService.seekToPosition(it) },
                    onToggleShuffle = { 
                        view.performHaptic(HapticType.LIGHT)
                        MusicService.setShuffleEnabled(!isShuffle) 
                    },
                    onToggleRepeat = {
                        view.performHaptic(HapticType.LIGHT)
                        MusicService.setRepeatMode(when (repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
                            else -> Player.REPEAT_MODE_OFF
                        })
                    },
                    onToggleArtworkStyle = {
                        val styles = listOf("VINYL", "CARD", "SONIC_REACTOR", "CASSETTE", "CYBER_ORB", "WAVE", "ECLIPSE")
                        val currentIdx = styles.indexOf(artworkStyle.uppercase())
                        val nextIdx = if (currentIdx == -1) 0 else (currentIdx + 1) % styles.size
                        val newStyle = styles[nextIdx]
                        artworkStyle = newStyle
                        appPreferences.setMusicArtworkStyle(newStyle)
                        val themeName = when (newStyle) {
                            "VINYL" -> "Vinyl Record"
                            "CARD" -> "Frosted Studio Card"
                            "SONIC_REACTOR" -> "Sonic Reactor"
                            "CASSETTE" -> "Studio Cassette"
                            "CYBER_ORB" -> "Aurora Orb"
                            "WAVE" -> "Aurora Wave"
                            "ECLIPSE" -> "Celestial Eclipse"
                            else -> newStyle
                        }
                        showInstantHud(Icons.Rounded.Palette, "Visual Theme", themeName, c.accentBlue)
                    },
                    onFavoriteToggle = {
                        view.performHaptic(HapticType.MEDIUM)
                        toggleSongFavorite(song)
                    },
                    onOpenQueue = { view.performHaptic(HapticType.LIGHT); showQueueSheet = true },
                    onOpenVisualStyleDialog = { view.performHaptic(HapticType.LIGHT); showVisualStyleDialog = true },
                    onOpenSleepTimer = { view.performHaptic(HapticType.LIGHT); showSleepDialog = true },
                    onOpenSongInfo = { view.performHaptic(HapticType.LIGHT); songInfoTarget = song; showSongInfoDialog = true },
                    onOpenMoreOptions = {
                        view.performHaptic(HapticType.LIGHT)
                        songForContextMenu = song
                    },
                    hudFeedback = hudFeedback,
                    soundMode = soundMode,
                    onSelectSoundMode = { mode ->
                        applySoundMode(mode, notify = true)
                        view.performHaptic(HapticType.LIGHT)
                    },
                    onCycleSoundMode = {
                        val nextMode = soundMode.next()
                        applySoundMode(nextMode, notify = true)
                        view.performHaptic(HapticType.LIGHT)
                    },
                    onToggleHapticsFeedback = { nextEnabled, routeLabel ->
                        showInstantHud(
                            Icons.Rounded.Vibration,
                            if (nextEnabled) "Beat Haptics On" else "Beat Haptics Off",
                            if (nextEnabled) "Synced to beats · $routeLabel (hold to tune)" else "Song beat vibration turned off",
                            c.accentBlue
                        )
                    },
                    isOnlineTrack = com.example.ymediaplayer.data.OnlineTrackStoreCodec.isOnlineTrackUriString(song.uri.toString()),
                    downloadState = songDownloads[song.uri.toString()],
                    isDownloaded = remember(song.uri, completedDownloadRev) {
                        com.example.ymediaplayer.data.OnlineTrackStoreCodec.isOnlineTrackUriString(song.uri.toString()) &&
                            com.example.ymediaplayer.data.online.OnlineMusicDownloader.isDownloaded(context, song)
                    },
                    onDownloadTrack = { triggerSongDownload(song) },
                    onClose = { showFullScreenPlayer = false }
                )
            }
        }

        // ─── Visual Theme Picker Dialog ──────────────────────────────────
        if (showVisualStyleDialog) {
            VisualStylePickerDialog(
                currentStyle = artworkStyle,
                onSelectStyle = { newStyle ->
                    artworkStyle = newStyle
                    appPreferences.setMusicArtworkStyle(newStyle)
                    showVisualStyleDialog = false
                    val themeName = when (newStyle) {
                        "VINYL" -> "Vinyl Record"
                        "CARD" -> "Frosted Studio Card"
                        "SONIC_REACTOR" -> "Sonic Reactor"
                        "CASSETTE" -> "Studio Cassette"
                        "CYBER_ORB" -> "Aurora Orb"
                        "WAVE" -> "Aurora Wave"
                        "ECLIPSE" -> "Celestial Eclipse"
                        else -> newStyle
                    }
                    showInstantHud(Icons.Rounded.Palette, "Visual Theme", themeName, c.accentBlue)
                },
                onDismiss = { showVisualStyleDialog = false }
            )
        }

        // ─── Play Queue Bottom Sheet ────────────────────────────────────────
        if (showQueueSheet) {
            QueueDialog(
                queue = MusicService.currentPlaylist,
                currentSong = currentlyPlaying,
                isPlaying = isPlaying,
                onSelectSong = { song -> playSongForce(song, MusicService.currentPlaylist); showQueueSheet = false },
                onDismiss = { showQueueSheet = false }
            )
        }

        onlineSongForOptions?.let { targetSong ->
            val targetDlState = songDownloads[targetSong.uri.toString()]
            val targetDownloaded = remember(targetSong.uri, completedDownloadRev) {
                com.example.ymediaplayer.data.online.OnlineMusicDownloader.isDownloaded(context, targetSong)
            }
            OnlineSongOptionsSheet(
                song = targetSong,
                source = if (com.example.ymediaplayer.data.online.JioSaavnClient.isJioSaavnUri(targetSong.uri)) {
                    OnlineMusicSource.JIOSAAVN
                } else {
                    OnlineMusicSource.YOUTUBE_MUSIC
                },
                downloadState = targetDlState,
                isDownloaded = targetDownloaded,
                onDismiss = { onlineSongForOptions = null },
                onPlayNow = { playSongForce(targetSong, onlineCollectionSongs.ifEmpty { onlineSongs }) },
                onPlayNext = {
                    if (MusicService.enqueueNext(targetSong)) {
                        showInstantHud(Icons.AutoMirrored.Rounded.PlaylistAdd, "Play Next", targetSong.title, c.accentBlue)
                    } else {
                        playSongForce(targetSong, onlineCollectionSongs.ifEmpty { onlineSongs })
                    }
                },
                onAddToQueue = {
                    if (MusicService.enqueueLast(targetSong)) {
                        showInstantHud(Icons.AutoMirrored.Rounded.QueueMusic, "Added to Queue", targetSong.title, c.accentBlue)
                    } else {
                        playSongForce(targetSong, onlineCollectionSongs.ifEmpty { onlineSongs })
                    }
                },
                onDownload = { triggerSongDownload(targetSong) },
                onStartRadio = {
                    coroutineScope.launch {
                        showInstantHud(Icons.Rounded.Radio, "Starting Radio", targetSong.title, c.accentBlue)
                        val radio = onlineRepository.getSongRadio(targetSong, limit = 20).getOrDefault(emptyList())
                        val queue = listOf(targetSong) + radio
                        playSongForce(targetSong, queue)
                    }
                },
                onOpenExternal = {
                    val targetUrl = targetSong.path.takeIf { it.startsWith("https://") }
                        ?: "https://music.youtube.com/search?q=${Uri.encode("${targetSong.title} ${targetSong.artist}")}"
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }
                }
            )
        }

        // ─── Sleep Timer Dialog ─────────────────────────────────────────────
        if (showSleepDialog) {
            SleepTimerDialog(
                currentRemainingSeconds = sleepTimerSecondsRemaining,
                onSetTimer = { minutes ->
                    MusicService.setSleepTimer(minutes)
                    showSleepDialog = false
                },
                onCancelTimer = {
                    MusicService.setSleepTimer(0)
                    showSleepDialog = false
                },
                onDismiss = { showSleepDialog = false }
            )
        }



        // ─── Song Info Dialog ───────────────────────────────────────────────
        if (showSongInfoDialog && songInfoTarget != null) {
            SongInfoDialog(song = songInfoTarget!!, onDismiss = { showSongInfoDialog = false; songInfoTarget = null })
        }

        // ─── Song Context Menu Sheet ─────────────────────────────────────────
        if (songForContextMenu != null) {
            val s = songForContextMenu!!
            val sIsOnline = com.example.ymediaplayer.data.OnlineTrackStoreCodec.isOnlineTrackUriString(s.uri.toString())
            val sDlState = if (sIsOnline) songDownloads[s.uri.toString()] else null
            val sDownloaded = remember(s.uri, completedDownloadRev) {
                sIsOnline && com.example.ymediaplayer.data.online.OnlineMusicDownloader.isDownloaded(context, s)
            }
            SongActionMenuSheet(
                song = s,
                isFavorite = isSongFavorite(s),
                isOnlineTrack = sIsOnline,
                downloadState = sDlState,
                isDownloaded = sDownloaded,
                onDownload = {
                    triggerSongDownload(s)
                    songForContextMenu = null
                },
                onPlayNext = {
                    val enqueued = MusicService.enqueueNext(s)
                    songForContextMenu = null
                    val message = when {
                        enqueued -> "Will play next: ${s.title}"
                        MusicService.currentMusicItem.value?.uri == s.uri -> "Already playing: ${s.title}"
                        else -> "Play a song before adding to Up Next"
                    }
                    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                },
                onAddToPlaylist = {
                    songForAddToPlaylist = s
                    songForContextMenu = null
                },
                onToggleFavorite = {
                    toggleSongFavorite(s)
                    songForContextMenu = null
                },
                onShare = {
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "audio/*"
                        putExtra(Intent.EXTRA_STREAM, s.uri)
                        putExtra(Intent.EXTRA_TEXT, "${s.title} - ${s.artist}")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "Share Music File"))
                    songForContextMenu = null
                },
                onOpenInExplorer = {
                    openMusicInFileExplorer(context, s)
                    songForContextMenu = null
                },
                onSearchInBrowser = {
                    searchMusicInBrowser(context, s)
                    songForContextMenu = null
                },
                onSearchOnYoutube = {
                    searchMusicOnYoutube(context, s)
                    songForContextMenu = null
                },
                onSetAsRingtone = {
                    setAsRingtone(context, s)
                    songForContextMenu = null
                },
                onCopyInfo = {
                    copyTrackInfo(context, s)
                    songForContextMenu = null
                },
                onDelete = {
                    songPendingDelete = s
                    if (appPreferences.isConfirmDeleteEnabled()) showDeleteConfirmDialog = true
                    else coroutineScope.launch { handleMusicDelete(fileManager.deleteVideos(listOf(s.uri))) }
                    songForContextMenu = null
                },
                onViewDetails = {
                    songInfoTarget = s
                    showSongInfoDialog = true
                    songForContextMenu = null
                },
                onDismiss = { songForContextMenu = null }
            )
        }

        // ─── Delete Confirmation Dialog ──────────────────────────────────────
        if (showDeleteConfirmDialog && songPendingDelete != null) {
            val targetSong = songPendingDelete!!
            AlertDialog(
                onDismissRequest = {
                    showDeleteConfirmDialog = false
                    songPendingDelete = null
                },
                modifier = Modifier.premiumGlass(),
        containerColor = Color.Transparent,
                icon = {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = null,
                        tint = Color(0xFFE53935),
                        modifier = Modifier.size(32.dp)
                    )
                },
                title = {
                    Text(
                        "Delete Music File?",
                        color = c.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                },
                text = {
                    Column {
                        Text(
                            if (FileManager.supportsRecycleBin()) "Move \"${targetSong.title}\" to your device's Recycle Bin?" else "Are you sure you want to permanently delete \"${targetSong.title}\" from your device?",
                            color = c.textSecondary,
                            fontSize = 14.sp
                        )
                        if (targetSong.path.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                targetSong.path,
                                color = c.textSecondary.copy(alpha = 0.7f),
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val toDelete = songPendingDelete
                            showDeleteConfirmDialog = false
                            if (toDelete != null) {
                                coroutineScope.launch {
                                    val result = fileManager.deleteVideos(listOf(toDelete.uri))
                                    handleMusicDelete(result)
                                }
                            }
                        }
                    ) {
                        Text("Delete", color = Color(0xFFE53935), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showDeleteConfirmDialog = false
                            songPendingDelete = null
                        }
                    ) {
                        Text("Cancel", color = c.textSecondary)
                    }
                }
            )
        }

        // ─── Create Playlist Dialog ──────────────────────────────────────────
        if (showCreatePlaylistDialog) {
            CreatePlaylistDialog(
                onCreate = { name ->
                    if (appPreferences.createPlaylist(name)) {
                        playlists = appPreferences.getPlaylists()
                        android.widget.Toast.makeText(context, "Playlist created: $name", android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        android.widget.Toast.makeText(context, "Playlist already exists or invalid", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    showCreatePlaylistDialog = false
                },
                onDismiss = { showCreatePlaylistDialog = false }
            )
        }

        // ─── Add To Playlist Dialog ──────────────────────────────────────────
        if (songForAddToPlaylist != null) {
            val s = songForAddToPlaylist!!
            AddToPlaylistDialog(
                song = s,
                playlists = playlists,
                onSelectPlaylist = { plName ->
                    appPreferences.addSongToPlaylist(plName, s.uri.toString())
                    playlists = appPreferences.getPlaylists()
                    android.widget.Toast.makeText(context, "Added to $plName", android.widget.Toast.LENGTH_SHORT).show()
                    songForAddToPlaylist = null
                },
                onCreateNew = {
                    showCreatePlaylistDialog = true
                },
                onDismiss = { songForAddToPlaylist = null }
            )
        }

    }
}

private fun formatTotalDuration(songs: List<MusicItem>): String {
    val totalMs = songs.sumOf { it.duration }
    val minutes = totalMs / 1000 / 60
    return if (minutes >= 60) "${minutes / 60} hr ${minutes % 60} min" else "$minutes min"
}

private fun openMusicInFileExplorer(context: Context, song: MusicItem) {
    var opened = false

    // 1. Try DocumentsUI / Storage Access Framework directory intent
    try {
        val relPath = song.relativePath.trim('/')
        val docUri = if (relPath.isNotEmpty()) {
            DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:$relPath"
            )
        } else {
            DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:Music"
            )
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(docUri, DocumentsContract.Document.MIME_TYPE_DIR)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        opened = true
    } catch (_: Exception) {}

    // 2. Try parent folder via FileProvider
    if (!opened && song.path.isNotBlank()) {
        try {
            val file = File(song.path)
            val parentFolder = file.parentFile
            if (parentFolder != null && parentFolder.exists()) {
                val folderUri = androidx.core.content.FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    parentFolder
                )
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(folderUri, "resource/folder")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(intent, "Open Folder in File Manager"))
                opened = true
            }
        } catch (_: Exception) {}
    }

    // 3. Try viewing audio URI with chooser
    if (!opened) {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(song.uri, "audio/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Open Audio File With"))
            opened = true
        } catch (_: Exception) {}
    }

    if (opened) {
        Toast.makeText(context, "Opening file location...", Toast.LENGTH_SHORT).show()
    } else {
        val displayPath = song.path.ifBlank { song.relativePath.ifBlank { song.uri.toString() } }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("File Path", displayPath))
        Toast.makeText(context, "Location copied: $displayPath", Toast.LENGTH_LONG).show()
    }
}

private fun searchMusicInBrowser(context: Context, song: MusicItem) {
    try {
        val query = "${song.title} ${song.artist}".trim()
        val webSearchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (webSearchIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(webSearchIntent)
        } else {
            val browserIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(browserIntent)
        }
    } catch (_: Exception) {
        try {
            val query = "${song.title} ${song.artist}".trim()
            val browserIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(browserIntent)
        } catch (e: Exception) {
            Toast.makeText(context, "Could not open browser", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun searchMusicOnYoutube(context: Context, song: MusicItem) {
    val query = "${song.title} ${song.artist}".trim()
    try {
        val youtubeIntent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra("query", query)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        if (youtubeIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(youtubeIntent)
        } else {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(webIntent)
        }
    } catch (_: Exception) {
        try {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(webIntent)
        } catch (e: Exception) {
            Toast.makeText(context, "Could not open YouTube", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun setAsRingtone(context: Context, song: MusicItem) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!Settings.System.canWrite(context)) {
                Toast.makeText(context, "Grant permission to set ringtone", Toast.LENGTH_LONG).show()
                val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return
            }
        }
        RingtoneManager.setActualDefaultRingtoneUri(
            context,
            RingtoneManager.TYPE_RINGTONE,
            song.uri
        )
        Toast.makeText(context, "Set as phone ringtone: ${song.title}", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        Toast.makeText(context, "Failed to set ringtone: ${e.localizedMessage ?: "Permission needed"}", Toast.LENGTH_SHORT).show()
    }
}

private fun copyTrackInfo(context: Context, song: MusicItem) {
    val info = buildString {
        appendLine("Title: ${song.title}")
        appendLine("Artist: ${song.artist}")
        appendLine("Album: ${song.album}")
        appendLine("Duration: ${formatTime(song.duration)}")
        if (song.size > 0L) appendLine("Size: ${formatSize(song.size)}")
        if (song.path.isNotBlank()) appendLine("File Path: ${song.path}")
        else if (song.relativePath.isNotBlank()) appendLine("Folder: ${song.relativePath}")
    }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("Track Info", info))
    Toast.makeText(context, "Track details copied to clipboard", Toast.LENGTH_SHORT).show()
}

// ─────────────────────────────────────────────────────────────────
// MNC-GRADE FEATURED PICK HERO CARD
// ─────────────────────────────────────────────────────────────────
@Composable
private fun FeaturedPickHeroCard(
    song: MusicItem,
    isCurrentSong: Boolean,
    isPlaying: Boolean,
    onPlayToggle: () -> Unit,
    onReroll: () -> Unit,
    onClick: () -> Unit,
    onShuffleAll: () -> Unit,
    totalCount: Int
) {
    val c = LocalAppColors.current
    val heroShape = RoundedCornerShape(22.dp)
    val (gradientColors, _) = remember(song.title) { getProceduralPalette(song.title + song.artist) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .shadow(
                elevation = 10.dp,
                shape = heroShape,
                ambientColor = gradientColors.first().copy(alpha = 0.4f),
                spotColor = gradientColors.last().copy(alpha = 0.5f)
            )
            .clip(heroShape)
            .border(
                1.4.dp,
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.35f),
                        c.glassBorder,
                        Color.White.copy(alpha = 0.08f)
                    )
                ),
                heroShape
            )
            .clickable(onClick = onClick)
    ) {
        // Full-card thumbnail background
        MusicAlbumArtImage(
            artUri = song.albumArtUri,
            iconSize = 80.dp,
            seedText = song.title + song.artist,
            modifier = Modifier.matchParentSize()
        )

        // Dark gradient scrim for crystal clear readability
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.45f),
                            Color.Black.copy(alpha = 0.70f),
                            Color.Black.copy(alpha = 0.90f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header Row: Featured badge + Reroll / Pick Another button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.22f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "FEATURED PICK",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }
                }

                Surface(
                    onClick = onReroll,
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.20f),
                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.35f)),
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Pick Another",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Body Row: Song Details and Large Play/Pause Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = song.artist,
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White.copy(alpha = 0.20f))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                formatTime(song.duration),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Auto-Selected",
                            color = Color.White.copy(alpha = 0.70f),
                            fontSize = 11.sp
                        )
                        if (isCurrentSong && isPlaying) {
                            Spacer(Modifier.width(8.dp))
                            BeatVisualizer(isPlaying = true, barCount = 4, height = 14.dp, withReflection = false)
                        }
                    }
                }

                Spacer(Modifier.width(12.dp))

                // Prominent Play/Pause Action Button
                FilledIconButton(
                    onClick = onPlayToggle,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isCurrentSong && isPlaying) c.accentBlue else Color.White,
                        contentColor = if (isCurrentSong && isPlaying) Color.White else Color.Black
                    ),
                    modifier = Modifier
                        .size(54.dp)
                        .shadow(if (c.isMatte && c.isDark) 0.dp else 10.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.White.copy(alpha = 0.5f))
                ) {
                    Icon(
                        imageVector = if (isCurrentSong && isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isCurrentSong && isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Footer Row: Shuffle All button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onShuffleAll,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Shuffle All ($totalCount)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                Text(
                    "Tap card to play",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 11.sp
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────
// SMART MIX CARD (LIBRARY QUICK ACCESS)
// ─────────────────────────────────────────────────────────────────
@Composable
private fun SmartMixCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    gradient: List<Color>,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .width(130.dp)
            .height(110.dp)
            .shadow(if (c.isMatte && c.isDark) 0.dp else 6.dp, shape)
            .clip(shape)
            .background(if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.cardBg) else Brush.linearGradient(gradient))
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Column {
                Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(subtitle, color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────
// ONLINE STREAMING QUICK PICK COMPONENT
// ─────────────────────────────────────────────────────────────────
@Composable
private fun QuickPickItem(
    song: MusicItem,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    val itemShape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .width(260.dp)
            .shadow(elevation = if (isCurrent) 6.dp else 3.dp, shape = itemShape, ambientColor = c.cardShadowColor, spotColor = c.cardShadowColor)
            .clip(itemShape)
            .background(
                if (isCurrent) Brush.verticalGradient(listOf(c.accentBlue.copy(0.22f), c.cardBgElevated))
                else (if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.cardBg) else Brush.verticalGradient(listOf(c.cardBgElevated, c.cardBg)))
            )
            .border(
                1.2.dp,
                if (isCurrent) Brush.verticalGradient(listOf(c.accentBlue, c.cardBorderHighlight, c.accentBlue.copy(0.5f)))
                else (if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.glassBorder) else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))),
                itemShape
            )
            .bounceClick(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MusicAlbumArtImage(
            artUri = song.albumArtUri,
            iconSize = 20.dp,
            modifier = Modifier
                .size(44.dp)
                .shadow(if (c.isMatte && c.isDark) 0.dp else 2.dp, RoundedCornerShape(10.dp))
                .clip(RoundedCornerShape(10.dp))
                .border(0.8.dp, c.cardBorderHighlight, RoundedCornerShape(10.dp))
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                song.title,
                color = if (isCurrent) c.accentBlue else c.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                song.artist,
                color = c.textSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isCurrent && isPlaying) {
            BeatVisualizer(isPlaying = true, barCount = 3, height = 16.dp, withReflection = false)
        } else {
            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = c.textSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

// ─────────────────────────────────────────────────────────────────
// ONLINE STREAMING ARTIST CARD (CIRCULAR AVATAR)
// ─────────────────────────────────────────────────────────────────
@Composable
private fun OnlineArtistCard(
    name: String,
    songs: List<MusicItem>,
    offlineAvatar: Uri?,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    val firstArt = offlineAvatar ?: songs.firstOrNull()?.albumArtUri
    val (colors, _) = remember(name) { getProceduralPalette(name) }
    var imageLoadFailed by remember(firstArt) { mutableStateOf(false) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(96.dp)
            .bounceClick(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .shadow(elevation = if (c.isMatte && c.isDark) 0.dp else 6.dp, shape = CircleShape, ambientColor = c.cardShadowColor, spotColor = c.cardShadowColor)
                .clip(CircleShape)
                .background(Brush.linearGradient(colors))
                .border(1.4.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), c.glassBorder, Color.White.copy(alpha = 0.08f))), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (firstArt != null && !imageLoadFailed) {
                AsyncImage(
                    model = firstArt,
                    contentDescription = "$name artwork",
                    contentScale = ContentScale.Crop,
                    onError = { imageLoadFailed = true },
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (firstArt == null || imageLoadFailed) {
                Text(
                    text = name.take(1).uppercase(),
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            name,
            color = c.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            "${songs.size} tracks",
            color = c.textSecondary,
            fontSize = 10.sp,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

// ─────────────────────────────────────────────────────────────────
// ONLINE STREAMING ALBUM CARD (SQUARE COVER)
// ─────────────────────────────────────────────────────────────────
@Composable
private fun OnlineAlbumCard(
    songs: List<MusicItem>,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    val firstSong = songs.firstOrNull()
    val rawAlbumTitle = firstSong?.album ?: "Unknown Album"
    val albumTitle = remember(rawAlbumTitle) {
        if (rawAlbumTitle.matches(Regex("^[0-9a-fA-F-]{16,}$"))) "Audio Collection"
        else rawAlbumTitle.ifBlank { "Unknown Album" }
    }
    val artist = firstSong?.artist ?: "Unknown Artist"
    val artUri = firstSong?.albumArtUri
    val cardShape = RoundedCornerShape(16.dp)

    Column(
        modifier = Modifier
            .width(130.dp)
            .bounceClick(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(130.dp)
                .shadow(elevation = if (c.isMatte && c.isDark) 0.dp else 8.dp, shape = cardShape, ambientColor = Color.Black.copy(0.6f), spotColor = c.cardShadowColor)
                .clip(cardShape)
                .background(c.cardBg)
                .border(1.4.dp, (if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.glassBorder) else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))), cardShape)
        ) {
            MusicAlbumArtImage(
                artUri = artUri,
                iconSize = 48.dp,
                seedText = albumTitle,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.75f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("${songs.size}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            albumTitle,
            color = c.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            artist,
            color = c.textSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ─────────────────────────────────────────────────────────────────
// RECENTLY PLAYED MUSIC CARD (SQUARE CARD WITH PLAY INDICATOR)
// ─────────────────────────────────────────────────────────────────
@Composable
private fun RecentlyPlayedMusicCard(
    song: MusicItem,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    val cardShape = RoundedCornerShape(16.dp)

    Column(
        modifier = Modifier
            .width(130.dp)
            .bounceClick(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(130.dp)
                .shadow(
                    elevation = if (isCurrent) 8.dp else 4.dp,
                    shape = cardShape,
                    ambientColor = if (isCurrent) c.accentBlue.copy(0.4f) else Color.Black.copy(0.6f),
                    spotColor = if (isCurrent) c.accentBlue.copy(0.5f) else c.cardShadowColor
                )
                .clip(cardShape)
                .background(c.cardBg)
                .border(
                    1.4.dp,
                    if (isCurrent) Brush.verticalGradient(listOf(c.accentBlue, c.cardBorderHighlight))
                    else (if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.glassBorder) else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))),
                    cardShape
                )
        ) {
            MusicAlbumArtImage(
                artUri = song.albumArtUri,
                iconSize = 48.dp,
                modifier = Modifier.fillMaxSize()
            )
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isPlaying) {
                        BeatVisualizer(isPlaying = true, barCount = 4, height = 24.dp, withReflection = false)
                    } else {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.75f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(formatTime(song.duration), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            song.title,
            color = if (isCurrent) c.accentBlue else c.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            song.artist,
            color = c.textSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ─────────────────────────────────────────────────────────────────
// MUSIC LIST ITEM
// ─────────────────────────────────────────────────────────────────
@Composable
fun MusicListItem(
    song: MusicItem,
    isCurrentlyPlaying: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    playCountBadge: String? = null,
    rank: Int? = null,
    showDivider: Boolean = true,
    onFavoriteToggle: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    val itemShape = RoundedCornerShape(14.dp)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 2.5.dp)
                .clip(itemShape)
                .then(
                    if (isCurrentlyPlaying) Modifier
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    c.accentBlue.copy(alpha = 0.20f),
                                    c.cardBgElevated.copy(alpha = 0.85f),
                                    Color.Transparent
                                )
                            )
                        )
                        .border(1.dp, c.accentBlue.copy(alpha = 0.4f), itemShape)
                    else Modifier
                )
                .combinedClickable(onLongClick = onLongClick, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (rank != null) {
                val rankColor = when (rank) {
                    1 -> Color(0xFFFFD166)
                    2 -> Color(0xFFCBD5E1)
                    3 -> Color(0xFFF4A261)
                    else -> c.textSecondary
                }
                Box(
                    modifier = Modifier.width(28.dp),
                    contentAlignment = if (rank == 1) Alignment.Center else Alignment.CenterStart
                ) {
                    if (rank == 1) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Canvas(modifier = Modifier.size(width = 18.dp, height = 13.dp)) {
                                val w = size.width
                                val h = size.height
                                val crownPath = Path().apply {
                                    moveTo(w * 0.08f, h * 0.88f)
                                    lineTo(w * 0.02f, h * 0.28f)
                                    lineTo(w * 0.30f, h * 0.56f)
                                    lineTo(w * 0.50f, h * 0.14f)
                                    lineTo(w * 0.70f, h * 0.56f)
                                    lineTo(w * 0.98f, h * 0.28f)
                                    lineTo(w * 0.92f, h * 0.88f)
                                    close()
                                }
                                drawPath(
                                    path = crownPath,
                                    brush = Brush.verticalGradient(
                                        listOf(Color(0xFFFFE57F), Color(0xFFFFB300))
                                    )
                                )
                                drawRoundRect(
                                    color = Color(0xFFFFA000),
                                    topLeft = Offset(w * 0.08f, h * 0.84f),
                                    size = Size(w * 0.84f, h * 0.16f),
                                    cornerRadius = CornerRadius(h * 0.08f, h * 0.08f)
                                )
                                val tipRadius = w * 0.075f
                                drawCircle(Color(0xFFFFF3B0), radius = tipRadius, center = Offset(w * 0.04f, h * 0.24f))
                                drawCircle(Color(0xFFFF5252), radius = tipRadius * 1.1f, center = Offset(w * 0.50f, h * 0.10f))
                                drawCircle(Color(0xFFFFF3B0), radius = tipRadius, center = Offset(w * 0.96f, h * 0.24f))
                            }
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = "1",
                                color = Color(0xFFFFD166),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                lineHeight = 10.sp
                            )
                        }
                    } else {
                        Text(
                            text = "$rank",
                            color = rankColor,
                            fontSize = if (rank <= 3) 14.sp else 12.5.sp,
                            fontWeight = if (rank <= 3) FontWeight.ExtraBold else FontWeight.SemiBold
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .shadow(elevation = if (isCurrentlyPlaying) 6.dp else 2.dp, shape = RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
                    .border(0.8.dp, if (isCurrentlyPlaying) c.accentBlue.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
            ) {
                MusicAlbumArtImage(
                    artUri = song.albumArtUri,
                    iconSize = 20.dp,
                    seedText = song.title + song.artist,
                    modifier = Modifier.fillMaxSize()
                )
                if (isCurrentlyPlaying) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color.Black.copy(0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        BeatVisualizer(isPlaying = isPlaying, barCount = 4, height = 18.dp, withReflection = false)
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    song.title,
                    fontSize = 14.5.sp,
                    fontWeight = if (isCurrentlyPlaying) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCurrentlyPlaying) c.accentBlue else c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        song.artist,
                        fontSize = 12.sp,
                        color = c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        " • ${formatTime(song.duration)}",
                        fontSize = 11.5.sp,
                        color = c.textSecondary.copy(alpha = 0.7f)
                    )
                }
                if (playCountBadge != null) {
                    Spacer(Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(c.accentBlue.copy(alpha = 0.15f))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            playCountBadge,
                            color = c.accentBlue,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            IconButton(
                onClick = onFavoriteToggle,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) Color(0xFFFF4D6D) else c.textSecondary.copy(0.45f),
                    modifier = Modifier.size(19.dp)
                )
            }
            if (onMoreClick != null) {
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "Options",
                        tint = c.textSecondary.copy(0.7f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        if (showDivider) {
            val midTint = c.accentBlue.copy(alpha = if (c.isDark) 0.34f else 0.28f)
            val edgeTint = (if (c.isDark) Color.White else Color(0xFF475569))
                .copy(alpha = if (c.isDark) 0.08f else 0.10f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(1.dp)
                        .testTag("music_song_divider")
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    edgeTint,
                                    midTint,
                                    edgeTint,
                                    Color.Transparent
                                )
                            )
                        )
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────
// MINI PLAYER
// ─────────────────────────────────────────────────────────────────
@Composable
private fun MiniPlayer(
    song: MusicItem,
    isPlaying: Boolean,
    progressProvider: () -> Float,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit = {},
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    val miniShape = RoundedCornerShape(18.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = if (c.isMatte && c.isDark) 0.dp else 16.dp, shape = miniShape, ambientColor = Color.Black.copy(0.6f), spotColor = c.accentBlue.copy(0.35f))
            .clip(miniShape)
            .background((if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.cardBg) else Brush.verticalGradient(listOf(c.cardBgElevated, c.cardBg))))
            .border(1.2.dp, (if (c.isMatte && c.isDark) androidx.compose.ui.graphics.SolidColor(c.glassBorder) else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))), miniShape)
            .pointerInput(Unit) {
                var totalDragX = 0f
                var totalDragY = 0f
                detectDragGestures(
                    onDragStart = {
                        totalDragX = 0f
                        totalDragY = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        totalDragX += dragAmount.x
                        totalDragY += dragAmount.y
                    },
                    onDragEnd = {
                        if (totalDragY < -35f && kotlin.math.abs(totalDragY) > kotlin.math.abs(totalDragX)) {
                            onClick()
                        } else if (totalDragX < -50f) {
                            onNext()
                        } else if (totalDragX > 50f) {
                            onPrev()
                        }
                    }
                )
            }
            .clickable(onClick = onClick)
    ) {
        MusicAlbumArtImage(
            artUri = song.albumArtUri,
            iconSize = 40.dp,
            seedText = song.title + song.artist,
            modifier = Modifier.matchParentSize().blur(26.dp)
        )
        Box(modifier = Modifier.matchParentSize().background(Color.Black.copy(0.68f)))

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MusicAlbumArtImage(
                    artUri = song.albumArtUri,
                    iconSize = 22.dp,
                    seedText = song.title + song.artist,
                    modifier = Modifier
                        .size(44.dp)
                        .shadow(elevation = if (c.isMatte && c.isDark) 0.dp else 4.dp, shape = RoundedCornerShape(11.dp))
                        .clip(RoundedCornerShape(11.dp))
                        .border(1.dp, c.cardBorderHighlight, RoundedCornerShape(11.dp))
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        song.artist,
                        color = Color.White.copy(0.72f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isPlaying) {
                    BeatVisualizer(isPlaying = true, barCount = 4, height = 18.dp, withReflection = false)
                    Spacer(Modifier.width(8.dp))
                }
                IconButton(
                    onClick = onPrev,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Rounded.SkipPrevious, "Previous", tint = c.textPrimary, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = onPlayPause,
                    modifier = Modifier
                        .size(40.dp)
                        .shadow(elevation = if (c.isMatte && c.isDark) 0.dp else 6.dp, shape = CircleShape, ambientColor = c.accentBlue, spotColor = c.accentBlue)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(c.accentBlue, c.accentBlue.copy(0.85f))))
                ) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(23.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = onNext,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = c.textPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            // Continuous progress bar along bottom of mini player
            MiniPlayerBottomProgressBar(
                progressProvider = progressProvider,
                accentColor = c.accentBlue
            )
        }
    }
}

@Composable
private fun MiniPlayerBottomProgressBar(
    progressProvider: () -> Float,
    accentColor: Color
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.5.dp)
            .background(Color.White.copy(0.12f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progressProvider().coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(accentColor)
        )
    }
}

// ─────────────────────────────────────────────────────────────────
// FULL SCREEN PLAYER
// ─────────────────────────────────────────────────────────────────
@Composable
fun FullScreenMusicPlayer(
    song: MusicItem,
    isPlaying: Boolean,
    currentPosition: Long,
    duration: Long,
    isShuffle: Boolean,
    repeatMode: Int,
    artworkStyle: String,
    sleepTimerSecondsRemaining: Int,
    isFavorite: Boolean,
    onPlayPause: () -> Unit,
    onPausePlayback: () -> Unit = {},
    onResumePlayback: () -> Unit = {},
    onSetPlaybackParameters: (Float, Float) -> Unit = { _, _ -> },
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleArtworkStyle: () -> Unit,
    onSelectArtworkStyle: (String) -> Unit = {},
    onFavoriteToggle: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenVisualStyleDialog: () -> Unit = {},
    onOpenSleepTimer: () -> Unit,
    onOpenSongInfo: () -> Unit,
    onOpenMoreOptions: () -> Unit = {},
    soundMode: MusicSoundMode = MusicSoundMode.ORIGINAL,
    onCycleSoundMode: () -> Unit = {},
    onSelectSoundMode: (MusicSoundMode) -> Unit = {},
    hudFeedback: HudFeedback? = null,
    onToggleHapticsFeedback: (Boolean, String) -> Unit = { _, _ -> },
    isOnlineTrack: Boolean = false,
    downloadState: com.example.ymediaplayer.data.online.SongDownloadState? = null,
    isDownloaded: Boolean = false,
    onDownloadTrack: () -> Unit = {},
    onClose: () -> Unit
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val activity = context as? Activity
    val view = androidx.compose.ui.platform.LocalView.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val appPreferences = remember { com.example.ymediaplayer.data.AppPreferences(context) }
    var showLyrics by remember { mutableStateOf(false) }

    // Dynamic status bar: dark icons on light theme, crisp white icons on dark theme
    if (!view.isInEditMode) {
        DisposableEffect(c.isDark) {
            val window = activity?.window
            val insetsController = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, it.decorView) }
            val prevLightStatus = insetsController?.isAppearanceLightStatusBars ?: false
            insetsController?.isAppearanceLightStatusBars = !c.isDark
            onDispose {
                insetsController?.isAppearanceLightStatusBars = prevLightStatus
            }
        }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    var brightnessPct by remember {
        val lp = activity?.window?.attributes
        val currentVal = lp?.screenBrightness?.takeIf { it in 0.005f..1f }
        mutableFloatStateOf(if (currentVal != null) screenBrightnessToSlider(currentVal) else getSystemBrightness(context))
    }
    var showBrightnessBar by remember { mutableStateOf(false) }
    var brightnessTouchTrigger by remember { mutableLongStateOf(0L) }
    var hasUserAdjustedBrightness by remember { mutableStateOf(false) }

    LaunchedEffect(brightnessPct, hasUserAdjustedBrightness) {
        if (!hasUserAdjustedBrightness) return@LaunchedEffect
        val act = activity ?: return@LaunchedEffect
        val lp = act.window?.attributes ?: return@LaunchedEffect
        val targetHardware = sliderToScreenBrightness(brightnessPct)
        if (lp.screenBrightness != targetHardware) {
            lp.screenBrightness = targetHardware
            act.window?.attributes = lp
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val act = activity ?: return@onDispose
            val lp = act.window?.attributes ?: return@onDispose
            if (lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                act.window?.attributes = lp
            }
        }
    }

    var volumePct by remember {
        val vol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        mutableFloatStateOf(vol.toFloat() / maxVolume.toFloat())
    }
    var showVolumeBar by remember { mutableStateOf(true) }
    var volumeTouchTrigger by remember { mutableLongStateOf(1L) }
    var isVolumeSliderDragging by remember { mutableStateOf(false) }
    var lastVolumeDragMs by remember { mutableLongStateOf(0L) }

    val applyGuardedVolume: (Float, Boolean) -> Unit = { requestedRatio, isContinuousDrag ->
        val earphonesActive = com.example.ymediaplayer.player.AudioOutputController.isActivelyUsingEarphones(context)
        val currentSystemRatio = (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
        if (earphonesActive && currentSystemRatio > com.example.ymediaplayer.player.EarphoneVolumeGuard.SAFE_RATIO + 0.01f) {
            com.example.ymediaplayer.player.EarphoneVolumeGuard.markAlreadyAboveSafe()
        }
        val decision = com.example.ymediaplayer.player.EarphoneVolumeGuard.evaluateVolumeChange(
            requestedRatio = requestedRatio,
            earphonesActive = earphonesActive,
            isContinuousDrag = isContinuousDrag
        )
        val allowed = decision.allowedRatio.coerceIn(0f, 1f)
        volumePct = allowed
        lastVolumeDragMs = android.os.SystemClock.elapsedRealtime()
        val newVol = (allowed * maxVolume).roundToInt().coerceIn(0, maxVolume)
        if (newVol != audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVol, 0)
        }
        if (decision.triggeredWarning) {
            view.performHaptic(HapticType.MEDIUM)
            com.example.ymediaplayer.player.AudioOutputController.triggerHighVolumeWarning()
        }
    }

    DisposableEffect(audioManager, maxVolume) {
        com.example.ymediaplayer.player.AudioOutputController.refreshConnectionState(context)
        val deviceCallback = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>?) {
                com.example.ymediaplayer.player.AudioOutputController.refreshConnectionState(context)
            }
            override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>?) {
                com.example.ymediaplayer.player.AudioOutputController.refreshConnectionState(context)
            }
        }
        audioManager.registerAudioDeviceCallback(deviceCallback, null)
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: android.content.Intent?) {
                if (!isVolumeSliderDragging && android.os.SystemClock.elapsedRealtime() - lastVolumeDragMs > 500L) {
                    val vol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    volumePct = (vol.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
                    showVolumeBar = true
                    volumeTouchTrigger = android.os.SystemClock.elapsedRealtime().coerceAtLeast(1L)
                }
            }
        }
        val filter = android.content.IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    LaunchedEffect(brightnessTouchTrigger) {
        if (brightnessTouchTrigger > 0L) {
            delay(1800L)
            showBrightnessBar = false
            brightnessTouchTrigger = 0L
        }
    }

    LaunchedEffect(volumeTouchTrigger, isVolumeSliderDragging) {
        if (!isVolumeSliderDragging && volumeTouchTrigger > 0L) {
            delay(2000L)
            showVolumeBar = false
            volumeTouchTrigger = 0L
        }
    }

    // ─── DJ Turntable Dynamic Scratch State ──────────────────────────────
    var isDjScratching by remember { mutableStateOf(false) }
    var djScrubPosition by remember { mutableStateOf<Long?>(null) }
    var djScratchDeltaSeconds by remember { mutableFloatStateOf(0f) }
    var djScratchDirection by remember { mutableIntStateOf(0) }
    var manualScratchAngle by remember { mutableFloatStateOf(0f) }
    var lastDiscTapTime by remember { mutableLongStateOf(0L) }
    val coroutineScope = rememberCoroutineScope()

    val scratchAudio = remember(song.uri, artworkStyle) {
        com.example.ymediaplayer.player.VinylScratchAudio(context.applicationContext, song.uri)
    }
    var scratchWasPlaying by remember { mutableStateOf(false) }
    var scratchGestureGeneration by remember { mutableIntStateOf(0) }
    LaunchedEffect(scratchAudio, (djScrubPosition ?: currentPosition) / 2000L, isDjScratching) {
        if (artworkStyle.equals("VINYL", ignoreCase = true)) scratchAudio.prepare(djScrubPosition ?: currentPosition)
    }
    DisposableEffect(scratchAudio) {
        onDispose {
            scratchAudio.close()
            if (isDjScratching) {
                if (MusicService.currentMusicItem.value?.uri == song.uri) {
                    djScrubPosition?.let { onSeek(it) }
                    if (scratchWasPlaying) onResumePlayback() else onPausePlayback()
                }
                isDjScratching = false
                djScrubPosition = null
            }
        }
    }

    val effectivePosition = djScrubPosition ?: currentPosition

    // Smooth inertia rotation & native refresh-rate audio interpolation (zero recomposition jitter)
    val spinAngle = remember { Animatable(0f) }
    val liveEnergy by com.example.ymediaplayer.service.AudioReactor.energy
    val liveBass by com.example.ymediaplayer.service.AudioReactor.bassPulse
    val liveBands by com.example.ymediaplayer.service.AudioReactor.bands
    val liveWaveform by com.example.ymediaplayer.service.AudioReactor.waveformData

    val currentIsPlayingState by rememberUpdatedState(isPlaying)
    val currentIsScratchingState by rememberUpdatedState(isDjScratching)
    val latestBandsState by rememberUpdatedState(liveBands)
    val latestWaveState by rememberUpdatedState(liveWaveform)
    val displayBands = remember { FloatArray(com.example.ymediaplayer.service.AudioReactor.NUM_BANDS) { 0.04f } }
    val displayWave = remember { FloatArray(com.example.ymediaplayer.service.AudioReactor.WAVEFORM_POINTS) { 0f } }
    var visualPhase by remember { mutableFloatStateOf(0f) }
    var visualMotion by remember { mutableFloatStateOf(0f) }
    var visualFrameTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isPlaying, isDjScratching, artworkStyle) {
        val frameScope = this
        var lastFrameNs = 0L
        var angularVelocity = if (isPlaying && !isDjScratching) 25f else 0f
        var settledIdleFrames = 0
        while (true) {
            val shouldRun = currentIsPlayingState ||
                angularVelocity > 0.05f ||
                visualMotion > 0.002f ||
                settledIdleFrames < 28
            if (!shouldRun) break

            withFrameNanos { frameNs ->
                val dt = if (lastFrameNs == 0L) 0.016f
                else ((frameNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastFrameNs = frameNs

                if (currentIsScratchingState) {
                    angularVelocity = 0f
                } else {
                    val targetVel = if (currentIsPlayingState) 25f else 0f
                    val velFactor = 1f - kotlin.math.exp(-3.4f * dt)
                    angularVelocity += (targetVel - angularVelocity) * velFactor
                    if (angularVelocity > 0.02f) {
                        val nextAngle = (spinAngle.value + angularVelocity * dt) % 360000f
                        frameScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                            spinAngle.snapTo(nextAngle)
                        }
                    }
                }

                val motionTarget = if (currentIsPlayingState) 1f else 0f
                visualMotion += (motionTarget - visualMotion) * (1f - kotlin.math.exp(-5f * dt))
                visualPhase += dt * 0.72f * visualMotion
                if (currentIsPlayingState) {
                    settledIdleFrames = 0
                } else {
                    settledIdleFrames++
                }

                val smoothRate = 1f - kotlin.math.exp(-9.0f * dt)
                val targetBands = latestBandsState
                for (i in displayBands.indices) {
                    val t = if (currentIsPlayingState && i < targetBands.size) targetBands[i] else 0.04f
                    displayBands[i] = displayBands[i] + (t - displayBands[i]) * smoothRate
                }
                val targetWave = latestWaveState
                for (i in displayWave.indices) {
                    val t = if (currentIsPlayingState && i < targetWave.size) targetWave[i] else 0f
                    displayWave[i] = displayWave[i] + (t - displayWave[i]) * smoothRate
                }
                visualFrameTick++
            }
        }
    }

    val reactiveEnergy by animateFloatAsState(
        targetValue = if (isPlaying) liveEnergy else 0f,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "reactiveEnergy"
    )

    // Calm, soft ambient glow (no strobing or disco dance pulse)
    val ambientGlowAlpha = if (isPlaying) (0.20f + reactiveEnergy * 0.14f).coerceIn(0.18f, 0.34f) else 0.14f

    // Turntable Tonearm Angle: 0f (at rest off-platter) -> 26f (sits on record grooves when playing or DJ scratching)
    val tonearmAngle by animateFloatAsState(
        targetValue = if (isPlaying || isDjScratching) 26f else 0f,
        animationSpec = tween(550, easing = FastOutSlowInEasing),
        label = "tonearmAngle"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (c.isDark) Color(0xFF090A10) else Color(0xFFF4F6FA))
            .pointerInput(Unit) {
                var isVertical = false
                var isHorizontal = false
                var isLeft = false
                var isGestureAllowed = false

                detectDragGestures(
                    onDragStart = { offset ->
                        isVertical = false
                        isHorizontal = false
                        // Left 22% controls brightness; volume is adjusted strictly via the top horizontal slider.
                        val isLeftZone = offset.x <= size.width * 0.22f
                        isGestureAllowed = isLeftZone
                        isLeft = isLeftZone
                    },
                    onDragEnd = {
                        if (isGestureAllowed && isVertical && isLeft) {
                            brightnessTouchTrigger = System.currentTimeMillis()
                        }
                        isGestureAllowed = false
                    },
                    onDragCancel = {
                        if (isGestureAllowed && isVertical && isLeft) {
                            brightnessTouchTrigger = System.currentTimeMillis()
                        }
                        isGestureAllowed = false
                    },
                    onDrag = { change, dragAmount ->
                        if (!isGestureAllowed || isDjScratching || !isLeft) return@detectDragGestures

                        if (!isVertical && !isHorizontal) {
                            if (abs(dragAmount.y) > abs(dragAmount.x) && abs(dragAmount.y) > 6f) {
                                isVertical = true
                            } else if (abs(dragAmount.x) > abs(dragAmount.y) && abs(dragAmount.x) > 6f) {
                                isHorizontal = true
                            }
                        }
                        if (isVertical) {
                            change.consume()
                            val barTravelPx = with(density) { 260.dp.toPx() }.coerceAtLeast(140f)
                            val dragDelta = -dragAmount.y / barTravelPx
                            brightnessPct = (brightnessPct + dragDelta).coerceIn(0.01f, 1f)
                            hasUserAdjustedBrightness = true
                            showBrightnessBar = true
                            showVolumeBar = false
                            brightnessTouchTrigger = 0L
                        }
                    }
                )
            }
    ) {
        // ─── Immersive Ambient Blurred Album Art Canvas ─────────────────────
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (c.isDark) Color(0xFF090A10) else Color(0xFFF4F6FA))
        ) {
            // Current artwork supplies the colors; heavy diffusion turns it into an ambient gradient.
            MusicAlbumArtImage(
                artUri = song.albumArtUri,
                iconSize = 72.dp,
                seedText = song.title + song.artist,
                modifier = Modifier
                    .fillMaxSize()
                    .scale(1.4f)
                    .blur(80.dp)
                    .alpha(if (c.isDark) 1.0f else 0.85f)
            )

            // Keep artwork colors visible in both themes rather than washing them out with white.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (c.isDark) {
                            Brush.radialGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0x6608090F),
                                    Color(0xDD08090F)
                                )
                            )
                        } else {
                            Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.12f),
                                    Color(0x38F0F4F8),
                                    Color(0x59EDF2F7)
                                )
                            )
                        }
                    )
            )

            // Protect header and transport readability while retaining color through the center.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (c.isDark) {
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xB308090F),
                                    Color(0x3308090F),
                                    Color(0xCC08090F)
                                )
                            )
                        } else {
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.62f),
                                    Color(0x1AF8FAFC),
                                    Color.White.copy(alpha = 0.68f)
                                )
                            )
                        }
                    )
            )
        }

        val configuration = androidx.compose.ui.platform.LocalConfiguration.current
        val screenWidthDp = configuration.screenWidthDp
        val screenHeightDp = configuration.screenHeightDp
        val isTablet = configuration.smallestScreenWidthDp >= 600 || screenWidthDp >= 600

        val adaptiveSpacerMid = if (screenHeightDp < 700) 10.dp else 18.dp
        val adaptiveSpacerSmall = if (screenHeightDp < 700) 8.dp else 14.dp
        val adaptivePlayOuterSize = if (screenHeightDp < 700) 74.dp else 84.dp
        val adaptivePlayInnerSize = if (screenHeightDp < 700) 66.dp else 76.dp
        val adaptivePlayIconSize = if (screenHeightDp < 700) 36.dp else 44.dp
        val bigCardSize = minOf(screenWidthDp - 72, screenHeightDp - 415).coerceIn(220, 304).dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = if (isTablet) 36.dp else 24.dp, vertical = if (screenHeightDp < 700) 6.dp else 12.dp)
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState(), enabled = screenHeightDp < 660),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ─── Header: Back, Sleep Timer Pill, Equalizer, Style, More ──────
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = if (c.isDark) Color.White else Color(0xFF0F172A),
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Sleep timer badge if active
                if (sleepTimerSecondsRemaining > 0) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.accentBlue.copy(0.85f))
                            .clickable { onOpenSleepTimer() }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "Timer: ${formatTime(sleepTimerSecondsRemaining * 1000L)}",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Text(
                        text = "Now playing",
                        color = if (c.isDark) Color.White.copy(0.65f) else Color(0xFF64748B),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            view.performHaptic(HapticType.LIGHT)
                            showLyrics = !showLyrics
                        },
                        modifier = Modifier.holdActionHint {
                            if (showLyrics) "Hide synced song lyrics" else "Show synced song lyrics"
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = "Toggle Synced Lyrics",
                            tint = if (showLyrics) c.accentBlue else (if (c.isDark) Color.White.copy(0.85f) else Color(0xFF334155)),
                            modifier = Modifier.size(23.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenQueue,
                        modifier = Modifier.holdActionHint { "Open upcoming songs queue" }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "Queue",
                            tint = if (c.isDark) Color.White.copy(0.85f) else Color(0xFF334155),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            view.performHaptic(HapticType.LIGHT)
                            onToggleArtworkStyle()
                        },
                        modifier = Modifier.holdActionHint {
                            val modeName = when (artworkStyle.uppercase()) {
                                "VINYL" -> "DJ Vinyl"
                                "SONIC_REACTOR" -> "Sonic Reactor"
                                else -> "Album Card"
                            }
                            "Switch player style · Current: $modeName"
                        }
                    ) {
                        AnimatedContent(
                            targetState = artworkStyle.uppercase(),
                            transitionSpec = {
                                (fadeIn(tween(180)) + scaleIn(initialScale = 0.82f, animationSpec = tween(180)))
                                    .togetherWith(fadeOut(tween(140)) + scaleOut(targetScale = 0.82f, animationSpec = tween(140)))
                            },
                            label = "themeIconTransition"
                        ) { currentStyle ->
                            val (styleIcon, styleColor) = when (currentStyle) {
                                "VINYL" -> Icons.Rounded.Album to c.accentBlue
                                "SONIC_REACTOR" -> Icons.Rounded.GraphicEq to c.accentGreen
                                else -> Icons.Rounded.CropPortrait to c.accentBlue
                            }
                            Icon(
                                imageVector = styleIcon,
                                contentDescription = "Switch player design",
                                tint = styleColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenMoreOptions,
                        modifier = Modifier.holdActionHint { "More song options (share, ringtone, details)" }
                    ) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "More options",
                            tint = if (c.isDark) Color.White.copy(0.82f) else Color(0xFF334155)
                        )
                    }
                }
            }

            // ─── Top Horizontal Volume Bar (Surface-Matched, Non-Dark) ─────
            Spacer(Modifier.height(if (screenHeightDp < 700) 6.dp else 10.dp))
            val topVolumeIcon = when {
                volumePct <= 0.001f -> Icons.AutoMirrored.Rounded.VolumeOff
                volumePct < 0.35f -> Icons.AutoMirrored.Rounded.VolumeMute
                volumePct < 0.70f -> Icons.AutoMirrored.Rounded.VolumeDown
                else -> Icons.AutoMirrored.Rounded.VolumeUp
            }
            MusicHorizontalVolumeBar(
                icon = topVolumeIcon,
                percentage = volumePct,
                isVisible = showVolumeBar || isVolumeSliderDragging,
                accentColor = c.accentBlue,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("music_volume_bar")
                    .semantics {
                        contentDescription = "Volume slider"
                        stateDescription = "${(volumePct * 100f).roundToInt()}% · ${if (showVolumeBar || isVolumeSliderDragging) "visible" else "hidden"}"
                    },
                onDragStateChange = { dragging ->
                    isVolumeSliderDragging = dragging
                    lastVolumeDragMs = android.os.SystemClock.elapsedRealtime()
                    if (dragging) {
                        showVolumeBar = true
                    } else {
                        com.example.ymediaplayer.player.EarphoneVolumeGuard.onDragEnded()
                        volumeTouchTrigger = android.os.SystemClock.elapsedRealtime().coerceAtLeast(1L)
                    }
                },
                onValueChange = {
                    applyGuardedVolume(it, true)
                    showVolumeBar = true
                    volumeTouchTrigger = android.os.SystemClock.elapsedRealtime().coerceAtLeast(1L)
                }
            )

            Spacer(if (screenHeightDp >= 660) Modifier.weight(1f) else Modifier.height(10.dp))

            // ─── Customizable Artwork: three player designs with double-tap like ───
            var showHeartBurst by remember { mutableStateOf(false) }
            val latestIsFavorite by rememberUpdatedState(isFavorite)
            val latestOnFavoriteToggle by rememberUpdatedState(onFavoriteToggle)
            val heartScale by animateFloatAsState(
                targetValue = if (showHeartBurst) 1.35f else 0f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
                label = "heartScale",
                finishedListener = { if (it > 0f) showHeartBurst = false }
            )
            val heartAlpha by animateFloatAsState(
                targetValue = if (showHeartBurst) 0.95f else 0f,
                animationSpec = tween(if (showHeartBurst) 100 else 400),
                label = "heartAlpha"
            )

            if (showLyrics) {
                KaraokeSyncedLyricsView(
                    song = song,
                    currentPosition = effectivePosition,
                    onSeek = onSeek,
                    accentColor = c.accentBlue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                )
            } else {
                val vinylSize = minOf(screenWidthDp - 64, screenHeightDp - 395).coerceIn(236, 316).dp
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("music_player_artwork")
                    .pointerInput(artworkStyle) {
                        if (artworkStyle.uppercase() != "VINYL") {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (!latestIsFavorite) {
                                        latestOnFavoriteToggle()
                                    } else {
                                        view.performHaptic(HapticType.LIGHT)
                                    }
                                    showHeartBurst = true
                                }
                            )
                        }
                    }
                ) {
                // Calm, soft ambient backdrop behind artwork (zero pulsing/dance ring effects)
                Box(
                    modifier = Modifier
                        .size(if (artworkStyle.uppercase() == "VINYL") vinylSize + 24.dp else 308.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    c.accentBlue.copy(alpha = ambientGlowAlpha),
                                    c.accentBlue.copy(alpha = ambientGlowAlpha * 0.35f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                Crossfade(
                    targetState = artworkStyle.uppercase(),
                    animationSpec = tween(260),
                    label = "artworkCrossfade"
                ) { currentTheme ->
                    when (currentTheme) {
                        "VINYL" -> {
                            // 1. Large Interactive DJ Vinyl Record with Enlarged HD Thumbnail & Real Turntable Scratch
                            Box(
                                modifier = Modifier.size(vinylSize + 20.dp, vinylSize + 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                // Enlarged Vinyl Disc Platter with Interactive DJ Scratch & Reverse Scrubbing
                                Box(
                                    modifier = Modifier
                                        .size(vinylSize)
                                        .shadow(
                                            if (c.isMatte && c.isDark) 0.dp else 30.dp,
                                            CircleShape,
                                            ambientColor = if (c.isDark) Color.Black else Color(0x35000000),
                                            spotColor = c.accentBlue.copy(0.45f)
                                        )
                                        .clip(CircleShape)
                                        .pointerInput(song.uri, duration, scratchAudio) {
                                            try { awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                val center = Offset(size.width / 2f, size.height / 2f)
                                                val dist = (down.position - center).getDistance()
                                                val maxRadius = size.width / 2f

                                                if (dist > maxRadius * 1.12f) return@awaitEachGesture
                                                down.consume()

                                                var lastTouchAngle = Math.toDegrees(
                                                    kotlin.math.atan2(
                                                        (down.position.y - center.y).toDouble(),
                                                        (down.position.x - center.x).toDouble()
                                                    )
                                                ).toFloat()

                                                var hasMovedSignificantly = false
                                                var accumulatedMovement = 0f
                                                var lastHapticMilestoneAngle = manualScratchAngle
                                                val wasPlayingWhenTouched = currentIsPlayingState
                                                var liveAudioPosition = MusicService.getPlaybackPositionMs()
                                                var startScratchPosition = liveAudioPosition

                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == down.id }
                                                    if (change == null || !change.pressed) break

                                                    val currentPos = change.position
                                                    val currentDist = (currentPos - center).getDistance()

                                                    if (currentDist > 18f) {
                                                        val currentTouchAngle = Math.toDegrees(
                                                            kotlin.math.atan2(
                                                                (currentPos.y - center.y).toDouble(),
                                                                (currentPos.x - center.x).toDouble()
                                                            )
                                                        ).toFloat()

                                                        var deltaAngle = currentTouchAngle - lastTouchAngle
                                                        while (deltaAngle > 180f) deltaAngle -= 360f
                                                        while (deltaAngle < -180f) deltaAngle += 360f

                                                        if (!hasMovedSignificantly) {
                                                            accumulatedMovement += kotlin.math.abs(deltaAngle)
                                                            val dragDist = (currentPos - down.position).getDistance()
                                                            if (accumulatedMovement > 4.5f && dragDist > 14f) {
                                                                hasMovedSignificantly = true
                                                                isDjScratching = true
                                                                view.performHaptic(HapticType.TICK)
                                                                // Anchor scratch starting point to current live timeline position
                                                                liveAudioPosition = MusicService.getPlaybackPositionMs()
                                                                startScratchPosition = liveAudioPosition
                                                                scratchGestureGeneration++
                                                                scratchWasPlaying = wasPlayingWhenTouched
                                                                onPausePlayback()
                                                                scratchAudio.begin(liveAudioPosition)
                                                            }
                                                        }

                                                        if (hasMovedSignificantly) {
                                                            change.consume()
                                                            lastTouchAngle = currentTouchAngle
                                                            manualScratchAngle += deltaAngle


                                                            // Tactile needle groove ticks every 14 degrees
                                                            if (kotlin.math.abs(manualScratchAngle - lastHapticMilestoneAngle) >= 14f) {
                                                                view.performHaptic(HapticType.TICK)
                                                                lastHapticMilestoneAngle = manualScratchAngle
                                                            }

                                                            if (kotlin.math.abs(deltaAngle) > 0.02f) {
                                                                djScratchDirection = if (deltaAngle > 0f) 1 else -1
                                                                // Realistic DJ platter sensitivity (~4.7s per 360° spin) for crisp "ik-jik" forward & reverse scratches
                                                                liveAudioPosition = scratchAudio.constrain(
                                                                    (liveAudioPosition + (deltaAngle * 13f).toLong())
                                                                        .coerceIn(0L, duration.coerceAtLeast(0L)))
                                                                djScrubPosition = liveAudioPosition
                                                                djScratchDeltaSeconds = (liveAudioPosition - startScratchPosition) / 1000f
                                                                scratchAudio.move(liveAudioPosition)
                                                            }
                                                        }
                                                    }
                                                }

                                                if (hasMovedSignificantly) {
                                                    scratchAudio.end()
                                                    onSeek(liveAudioPosition)
                                                    onSetPlaybackParameters(1.0f, 1.0f)
                                                    if (wasPlayingWhenTouched) onResumePlayback() else onPausePlayback()
                                                    view.performHaptic(HapticType.LIGHT)

                                                    val currentAngle = spinAngle.value + manualScratchAngle
                                                    coroutineScope.launch {
                                                        spinAngle.snapTo((currentAngle % 360f + 360f) % 360f)
                                                    }
                                                    manualScratchAngle = 0f

                                                    val completedScratchGeneration = scratchGestureGeneration
                                                    // Smooth handoff: hold djScrubPosition for 120ms to prevent seekbar bounce
                                                    coroutineScope.launch {
                                                        delay(120L)
                                                        if (scratchGestureGeneration == completedScratchGeneration) {
                                                        isDjScratching = false
                                                        djScrubPosition = null
                                                        djScratchDeltaSeconds = 0f
                                                        djScratchDirection = 0
                                                        }
                                                    }
                                                } else {
                                                    val now = System.currentTimeMillis()
                                                    if (now - lastDiscTapTime < 360L) {
                                                        if (!latestIsFavorite) {
                                                            latestOnFavoriteToggle()
                                                        } else {
                                                            view.performHaptic(HapticType.LIGHT)
                                                        }
                                                        showHeartBurst = true
                                                        lastDiscTapTime = 0L
                                                    } else {
                                                        lastDiscTapTime = now
                                                    }
                                                }
                                            }
                                            } finally {
                                                scratchAudio.end()
                                                if (isDjScratching) {
                                                    if (MusicService.currentMusicItem.value?.uri == song.uri) {
                                                        djScrubPosition?.let { onSeek(it) }
                                                        if (scratchWasPlaying) onResumePlayback() else onPausePlayback()
                                                    }
                                                    isDjScratching = false
                                                    djScrubPosition = null
                                                    manualScratchAngle = 0f
                                                }
                                            }
                                        }
                                        .background(
                                            Brush.radialGradient(
                                                listOf(
                                                    Color(0xFF141416),
                                                    Color(0xFF0D0D0F),
                                                    Color(0xFF060607)
                                                )
                                            )
                                        )
                                        .border(2.5.dp, Color.White.copy(0.12f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    VinylRecordHighlights(
                                        spin = { spinAngle.value + manualScratchAngle },
                                        modifier = Modifier.matchParentSize()
                                    )
                                    // Center Spinning Enlarged HD Album Art Label
                                    Box(
                                        modifier = Modifier
                                            .size(vinylSize * 0.56f)
                                            .shadow(if (c.isMatte && c.isDark) 0.dp else 12.dp, CircleShape)
                                            .clip(CircleShape)
                                            .border(2.5.dp, Color.White.copy(0.28f), CircleShape)
                                            .graphicsLayer { rotationZ = spinAngle.value + manualScratchAngle }
                                    ) {
                                        MusicAlbumArtImage(
                                            artUri = song.albumArtUri,
                                            iconSize = 54.dp,
                                            seedText = song.title + song.artist,
                                            highQuality = true,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .border(1.dp, Color.Black.copy(0.3f), CircleShape)
                                        )
                                    }

                                    // Spindle hole with metallic bushing
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.radialGradient(
                                                    listOf(
                                                        Color(0xFF4A4A52),
                                                        Color(0xFF1E1E22),
                                                        Color.Black
                                                    )
                                                )
                                            )
                                            .border(1.8.dp, Color(0xFFC0C0C8), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black)
                                        )
                                    }
                                }

                                // Turntable Tonearm Assembly (Pivots smoothly from rest onto vinyl grooves with needle friction)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 4.dp, y = (-4).dp)
                                        .graphicsLayer {
                                            transformOrigin = TransformOrigin(0.5f, 0.08f)
                                            rotationZ = tonearmAngle + if (isDjScratching) (djScratchDirection * 0.7f) else 0f
                                        }
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.width(42.dp)
                                    ) {
                                        // Pivot Base
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .shadow(if (c.isMatte && c.isDark) 0.dp else 6.dp, CircleShape)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.radialGradient(
                                                        listOf(
                                                            Color(0xFF707078),
                                                            Color(0xFF35353C),
                                                            Color(0xFF18181C)
                                                        )
                                                    )
                                                )
                                                .border(1.5.dp, Color(0xFFA0A0A8), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF18181C))
                                                    .border(1.dp, Color(0xFF888892), CircleShape)
                                            )
                                        }

                                        // Metallic Tonearm Tube
                                        Box(
                                            modifier = Modifier
                                                .width(4.5.dp)
                                                .height(vinylSize * 0.40f)
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            Color(0xFFB0B0B8),
                                                            Color(0xFFECECF0),
                                                            Color(0xFF909098)
                                                        )
                                                    )
                                                )
                                                .shadow(if (c.isMatte && c.isDark) 0.dp else 4.dp, RoundedCornerShape(2.dp))
                                        )

                                        // Cartridge & Stylus Headshell
                                        Box(
                                            modifier = Modifier
                                                .width(18.dp)
                                                .height(30.dp)
                                                .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            Color(0xFF2B2B30),
                                                            c.accentBlue,
                                                            Color(0xFF101014)
                                                        )
                                                    )
                                                )
                                                .border(0.8.dp, Color.White.copy(0.4f), RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp, bottomStart = 6.dp, bottomEnd = 6.dp)),
                                            contentAlignment = Alignment.BottomCenter
                                        ) {
                                            // Stylus needle tip
                                            Box(
                                                modifier = Modifier
                                                    .size(4.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isPlaying) Color(0xFF00F5D4) else Color(0xFFFFB703))
                                            )
                                        }
                                    }
                                }

                                // Floating DJ Scratch Live HUD Badge (cleanly placed beneath platter without covering vinyl artwork)
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = isDjScratching,
                                    enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.82f),
                                    exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.82f),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .offset(y = 28.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(22.dp),
                                        color = if (c.isDark) Color(0xF2080912) else Color(0xFAFFFFFF),
                                        border = BorderStroke(1.2.dp, Brush.horizontalGradient(listOf(Color(0xFF00B4D8), c.accentBlue))),
                                        shadowElevation = 18.dp
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (djScratchDirection >= 0) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
                                                contentDescription = null,
                                                tint = if (c.isDark) Color(0xFF00F5D4) else c.accentBlue,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = "DJ SCRATCH",
                                                    color = if (c.isDark) Color(0xFF00F5D4) else c.accentBlue,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Black,
                                                    letterSpacing = 1.2.sp
                                                )
                                                Text(
                                                    text = "${if (djScratchDeltaSeconds >= 0f) "+" else ""}${String.format(Locale.US, "%.1fs", djScratchDeltaSeconds)} • ${formatTime(effectivePosition)}",
                                                    color = if (c.isDark) Color.White else Color(0xFF0F172A),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> MusicVisualTheme(
                            style = currentTheme,
                            song = song,
                            progress = if (duration > 0) (effectivePosition.toFloat() / duration).coerceIn(0f, 1f) else 0f,
                            phase = { visualFrameTick; visualPhase },
                            spin = { spinAngle.value + manualScratchAngle },
                            energy = { reactiveEnergy },
                            bands = { displayBands },
                            waveform = { displayWave },
                            cardSize = bigCardSize
                        )
                    }
                }

            // Animated Heart Burst Overlay
            if (heartAlpha > 0.01f) {
                Icon(
                    Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = Color(0xFFFF3366),
                    modifier = Modifier
                        .size(110.dp)
                        .graphicsLayer {
                            scaleX = heartScale
                            scaleY = heartScale
                            alpha = heartAlpha
                        }
                )
            }
        }
        }

        Spacer(Modifier.height(adaptiveSpacerMid))

            // ─── Track Info & Heart Favorite ────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = if (c.isDark) Color.White else Color(0xFF0F172A),
                        fontSize = if (screenHeightDp < 700) 19.6.sp else 23.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        song.artist,
                        color = if (c.isDark) Color.White.copy(0.7f) else Color(0xFF64748B),
                        fontSize = if (screenHeightDp < 700) 14.sp else 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(
                            enabled = song.artist.isNotBlank() && !song.artist.equals("<unknown>", ignoreCase = true)
                        ) {
                            searchQueryInGoogle(context, song.artist)
                        }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            view.performHaptic(HapticType.LIGHT)
                            onOpenSongInfo()
                        },
                        modifier = Modifier.holdActionHint { "View song credits and audio details" }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(c.accentBlue.copy(alpha = 0.14f))
                                .border(1.dp, c.accentBlue.copy(alpha = 0.35f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = "Song details",
                                tint = c.accentBlue,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    if (isOnlineTrack) {
                        val isDlNow = downloadState?.status == com.example.ymediaplayer.data.online.SongDownloadStatus.DOWNLOADING
                        val isDlDone = isDownloaded || downloadState?.status == com.example.ymediaplayer.data.online.SongDownloadStatus.COMPLETED
                        IconButton(
                            onClick = {
                                if (!isDlNow) onDownloadTrack()
                            },
                            modifier = Modifier.holdActionHint {
                                when {
                                    isDlNow -> "Downloading ${(downloadState.progress * 100f).toInt()}% to Offline Music"
                                    isDlDone -> "Saved in Downloads/AllRounderPlayer/Offline Music"
                                    else -> "Download song to Downloads/AllRounderPlayer/Offline Music"
                                }
                            }
                        ) {
                            if (isDlNow) {
                                CircularProgressIndicator(
                                    progress = { downloadState.progress.coerceIn(0.05f, 1f) },
                                    modifier = Modifier.size(22.dp),
                                    color = c.accentBlue,
                                    strokeWidth = 2.4.dp
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background((if (isDlDone) c.accentGreen else c.accentBlue).copy(alpha = 0.14f))
                                        .border(1.dp, (if (isDlDone) c.accentGreen else c.accentBlue).copy(alpha = 0.35f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isDlDone) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                        contentDescription = "Download Song",
                                        tint = if (isDlDone) c.accentGreen else c.accentBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    IconButton(
                        onClick = onFavoriteToggle,
                        modifier = Modifier.holdActionHint {
                            if (isFavorite) "Remove song from Favorites" else "Save song to Favorites"
                        }
                    ) {
                        Icon(
                            if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isFavorite) Color(0xFFFF4D6D) else (if (c.isDark) Color.White.copy(0.7f) else Color(0xFF94A3B8)),
                            modifier = Modifier.size(if (screenHeightDp < 700) 28.dp else 32.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(adaptiveSpacerMid))

            // ─── Seekbar ────────────────────────────────────────────────────
            MusicSeekBar(
                currentPosition = effectivePosition,
                duration = duration,
                isPlaying = isPlaying,
                onSeek = onSeek
            )

            Spacer(Modifier.height(adaptiveSpacerSmall))

            // ─── Main Playback Controls: Prev, Play/Pause, Next ─────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(34.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onPrev,
                    modifier = Modifier.holdActionHint { "Play previous song" }
                ) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = if (c.isDark) Color.White else Color(0xFF0F172A),
                        modifier = Modifier.size(if (screenHeightDp < 700) 36.dp else 42.dp)
                    )
                }

                Box(
                    modifier = Modifier.size(adaptivePlayOuterSize),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(adaptivePlayOuterSize)
                            .clip(CircleShape)
                            .background(if (isPlaying) c.accentBlue.copy(alpha = 0.24f) else Color.Transparent)
                    )
                    Box(
                        modifier = Modifier
                            .size(adaptivePlayInnerSize)
                            .holdActionHint { if (isPlaying) "Pause song" else "Play song" }
                            .shadow(
                                if (c.isMatte && c.isDark) 0.dp else 20.dp,
                                CircleShape,
                                ambientColor = c.accentBlue,
                                spotColor = c.accentGreen
                            )
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(c.accentBlue, c.accentGreen)
                                )
                            )
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null,
                                onClick = onPlayPause
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = c.onAccent,
                            modifier = Modifier.size(adaptivePlayIconSize)
                        )
                    }
                }

                IconButton(
                    onClick = onNext,
                    modifier = Modifier.holdActionHint { "Play next song" }
                ) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = if (c.isDark) Color.White else Color(0xFF0F172A),
                        modifier = Modifier.size(if (screenHeightDp < 700) 36.dp else 42.dp)
                    )
                }
            }

            Spacer(Modifier.height(adaptiveSpacerMid))

            // ─── Bottom Rounded-Square Glass Action Row ─────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                val tileShape = RoundedCornerShape(14.dp)
                val tileSize = if (screenHeightDp < 700) 46.dp else 50.dp
                val inactiveBg = if (c.isDark) Color(0xFF151C32).copy(alpha = 0.80f) else Color(0xFFF1F5F9)
                val activeBg = if (c.isDark) c.accentBlue.copy(alpha = 0.24f) else c.accentBlue.copy(alpha = 0.14f)
                val inactiveBorder = if (c.isDark) Color.White.copy(alpha = 0.11f) else Color(0xFFCBD5E1)
                val activeBorder = c.accentBlue.copy(alpha = 0.75f)
                val labelColor = if (c.isDark) Color.White.copy(alpha = 0.65f) else Color(0xFF64748B)

                @Composable
                fun GlassActionTile(
                    label: String,
                    isActive: Boolean,
                    modifier: Modifier = Modifier,
                    holdHint: (() -> String)? = null,
                    onClick: () -> Unit,
                    onLongClick: (() -> Unit)? = null,
                    content: @Composable () -> Unit
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = modifier
                    ) {
                        Box(
                            modifier = Modifier
                                .size(tileSize)
                                .clip(tileShape)
                                .background(if (isActive) activeBg else inactiveBg)
                                .border(1.dp, if (isActive) activeBorder else inactiveBorder, tileShape)
                                .then(
                                    if (holdHint != null && onLongClick == null) {
                                        Modifier.holdActionHint(hint = holdHint)
                                    } else Modifier
                                )
                                .then(
                                    if (onLongClick != null) {
                                        Modifier.combinedClickable(
                                            onClick = onClick,
                                            onLongClick = onLongClick
                                        )
                                    } else {
                                        Modifier.clickable(onClick = onClick)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            content()
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = label,
                            color = if (isActive) (if (c.isDark) Color.White else Color(0xFF1E293B)) else labelColor,
                            fontSize = 11.sp,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                GlassActionTile(
                    label = "Shuffle",
                    isActive = isShuffle,
                    modifier = Modifier.weight(1f),
                    holdHint = { if (isShuffle) "Shuffle is ON · Tap to disable" else "Shuffle queue order" },
                    onClick = onToggleShuffle
                ) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (isShuffle) c.accentBlue else (if (c.isDark) Color.White.copy(0.88f) else Color(0xFF334155)),
                        modifier = Modifier.size(21.dp)
                    )
                }

                val eqActive = soundMode != MusicSoundMode.ORIGINAL
                var showSoundModeMenu by remember { mutableStateOf(false) }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                    GlassActionTile(
                        label = soundMode.shortName,
                        isActive = eqActive,
                        onClick = onCycleSoundMode,
                        onLongClick = { showSoundModeMenu = true }
                    ) {
                        Icon(
                            soundMode.icon,
                            contentDescription = "Equalizer: ${soundMode.displayName}",
                            tint = if (eqActive) c.accentBlue else (if (c.isDark) Color.White.copy(0.88f) else Color(0xFF334155)),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showSoundModeMenu,
                        onDismissRequest = { showSoundModeMenu = false },
                        containerColor = c.dropdownBg
                    ) {
                        MusicSoundMode.entries.forEach { mode ->
                            val selected = mode == soundMode
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = mode.displayName,
                                            color = if (selected) c.accentBlue else c.textPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                        Text(
                                            text = mode.description,
                                            color = c.textSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        mode.icon,
                                        contentDescription = null,
                                        tint = if (selected) c.accentBlue else c.textSecondary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                },
                                trailingIcon = if (selected) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(17.dp)) }
                                } else null,
                                onClick = {
                                    showSoundModeMenu = false
                                    onSelectSoundMode(mode)
                                }
                            )
                        }
                    }
                }

                MusicHapticsControl(
                    onToggleFeedback = onToggleHapticsFeedback,
                    modifier = Modifier.weight(1f),
                    tileStyle = true,
                    tileSize = tileSize,
                    labelText = "Vibrate",
                    inactiveBg = inactiveBg,
                    activeBg = activeBg,
                    inactiveBorder = inactiveBorder,
                    activeBorder = activeBorder,
                    labelColor = labelColor
                )

                val sleepActive = sleepTimerSecondsRemaining > 0
                GlassActionTile(
                    label = "Sleep",
                    isActive = sleepActive,
                    modifier = Modifier.weight(1f),
                    holdHint = {
                        if (sleepActive) "Sleep Timer active · Tap to adjust" else "Set music sleep timer"
                    },
                    onClick = onOpenSleepTimer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Bedtime,
                            contentDescription = "Sleep Timer",
                            tint = if (sleepActive) c.accentBlue else (if (c.isDark) Color.White.copy(0.88f) else Color(0xFF334155)),
                            modifier = Modifier.size(20.dp)
                        )
                        if (sleepActive) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .align(Alignment.TopEnd)
                                    .offset(x = 3.dp, y = (-2).dp)
                                    .clip(CircleShape)
                                    .background(c.accentBlue)
                            )
                        }
                    }
                }

                val repeatActive = repeatMode != Player.REPEAT_MODE_OFF
                GlassActionTile(
                    label = when (repeatMode) {
                        Player.REPEAT_MODE_ONE -> "Repeat 1"
                        Player.REPEAT_MODE_ALL -> "Repeat All"
                        else -> "Repeat"
                    },
                    isActive = repeatActive,
                    modifier = Modifier.weight(1f),
                    holdHint = {
                        when (repeatMode) {
                            Player.REPEAT_MODE_ONE -> "Repeating current song · Tap for Repeat All"
                            Player.REPEAT_MODE_ALL -> "Repeating all songs · Tap to turn off"
                            else -> "Repeat is OFF · Tap to repeat this song"
                        }
                    },
                    onClick = onToggleRepeat
                ) {
                    Icon(
                        if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Repeat",
                        tint = if (repeatActive) c.accentBlue else (if (c.isDark) Color.White.copy(0.88f) else Color(0xFF334155)),
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
        }

        // ─── Brightness Gesture Bar (Left) ──────────────────────────────────
        AnimatedVisibility(
            visible = showBrightnessBar,
            enter = fadeIn(tween(160)) + slideInHorizontally(initialOffsetX = { -it }),
            exit = fadeOut(tween(220)) + slideOutHorizontally(targetOffsetX = { -it }),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(y = (-10).dp)
                .padding(start = 6.dp)
        ) {
            val brightnessIcon = when {
                brightnessPct <= 0.05f -> Icons.Rounded.BrightnessLow
                brightnessPct < 0.40f -> Icons.Rounded.BrightnessLow
                brightnessPct < 0.75f -> Icons.Rounded.BrightnessMedium
                else -> Icons.Rounded.BrightnessHigh
            }
            MusicVerticalGestureBar(
                icon = brightnessIcon,
                percentage = brightnessPct,
                accentColor = c.accentBlue,
                onValueChange = {
                    brightnessPct = it.coerceIn(0.01f, 1f)
                    hasUserAdjustedBrightness = true
                    showBrightnessBar = true
                    brightnessTouchTrigger = System.currentTimeMillis()
                }
            )
        }

        // ─── Instant In-App HUD Feedback Pill ──────────────────────────────
        AnimatedVisibility(
            visible = hudFeedback != null && com.example.ymediaplayer.player.AudioOutputController.highVolumeWarningNonce.longValue <= 0L,
            enter = fadeIn(tween(90)) + scaleIn(
                initialScale = 0.88f,
                animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioMediumBouncy)
            ),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.92f, animationSpec = tween(140)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp, start = 24.dp, end = 24.dp)
        ) {
            hudFeedback?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = if (c.isDark) Color(0xEE141622) else Color(0xF5FFFFFF),
                    border = BorderStroke(1.1.dp, msg.accentColor.copy(alpha = 0.6f)),
                    shadowElevation = 14.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = msg.icon,
                            contentDescription = null,
                            tint = msg.accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = msg.title,
                                color = if (c.isDark) Color.White else Color(0xFF0F172A),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            if (msg.subtitle.isNotBlank()) {
                                Text(
                                    text = msg.subtitle,
                                    color = if (c.isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF64748B),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
private fun rememberGestureSliderHapticUpdater(
    percentage: Float,
    onValueChange: (Float) -> Unit
): State<(Float) -> Boolean> {
    val view = androidx.compose.ui.platform.LocalView.current
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val clampedPct = percentage.coerceIn(0f, 1f)
    var lastHapticMilestone by remember { mutableIntStateOf(((clampedPct * 100f) / 5f).roundToInt().coerceIn(0, 20)) }
    return rememberUpdatedState { newVal: Float ->
        val cl = newVal.coerceIn(0f, 1f)
        val milestone = ((cl * 100f) / 5f).roundToInt().coerceIn(0, 20)
        val hapticFired = milestone != lastHapticMilestone
        if (hapticFired) {
            lastHapticMilestone = milestone
            if (milestone == 0) {
                view.performHaptic(HapticType.LIGHT)
            } else if (milestone == 20) {
                view.performHaptic(HapticType.MEDIUM)
            } else {
                view.performLevelHaptic((milestone / 20f).coerceIn(0.05f, 1.0f))
            }
        }
        latestOnValueChange(cl)
        hapticFired
    }
}

// ─────────────────────────────────────────────────────────────────
// MUSIC HORIZONTAL VOLUME BAR (Top Bar, Non-Dark Surface-Matched)
// ─────────────────────────────────────────────────────────────────
@Composable
private fun MusicHorizontalVolumeBar(
    icon: ImageVector,
    percentage: Float,
    isVisible: Boolean,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onDragStateChange: (Boolean) -> Unit = {}
) {
    val c = LocalAppColors.current
    val secondaryColor = c.accentGreen
    val view = androidx.compose.ui.platform.LocalView.current
    val clampedPct = percentage.coerceIn(0f, 1f)
    var isPressed by remember { mutableStateOf(false) }
    val idleAnimatedPct by animateFloatAsState(
        targetValue = clampedPct,
        animationSpec = spring(
            stiffness = Spring.StiffnessMediumLow,
            dampingRatio = Spring.DampingRatioNoBouncy
        ),
        label = "smoothMusicHorizontalVolumePct"
    )
    val animatedPct = if (isPressed) clampedPct else idleAnimatedPct
    val barAlpha by animateFloatAsState(
        targetValue = if (isVisible || isPressed) 1f else 0f,
        animationSpec = tween(durationMillis = if (isVisible || isPressed) 160 else 260),
        label = "musicHorizontalVolumeAlpha"
    )

    val latestOnDragStateChange by rememberUpdatedState(onDragStateChange)
    val latestUpdateValue by rememberGestureSliderHapticUpdater(clampedPct, onValueChange)

    val cornerRadius = 18.dp
    // Neutral surface without dark slate fill so it seamlessly matches the player/card theme canvas
    val cardSurfaceColor = if (c.isDark) Color.White.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.82f)
    val cardBorderColor = if (c.isDark) Color.White.copy(alpha = 0.16f) else Color(0xFFCBD5E1)
    val contentTint = if (c.isDark) Color.White.copy(alpha = 0.92f) else Color(0xFF1E293B)
    val inactiveTrackColor = if (c.isDark) Color.White.copy(alpha = 0.24f) else Color(0xFFCBD5E1)

    // Keep touch region active even when bar fades out after 2s so sliding there wakes it immediately.
    Box(
        modifier = modifier
            .height(38.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val totalW = size.width.toFloat().coerceAtLeast(1f)
                    val trackLeft = 42.dp.toPx()
                    val trackRight = (totalW - 14.dp.toPx()).coerceAtLeast(trackLeft + 1f)
                    val trackSpan = (trackRight - trackLeft).coerceAtLeast(1f)

                    fun pctForX(x: Float): Float =
                        ((x - trackLeft) / trackSpan).coerceIn(0f, 1f)

                    val downX = down.position.x
                    var hasMoved = false
                    isPressed = true
                    latestOnDragStateChange(true)

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break

                            val currentX = change.position.x
                            if (hasMoved || abs(currentX - downX) > 2f) {
                                hasMoved = true
                                latestUpdateValue(pctForX(currentX))
                                change.consume()
                            }
                        }

                        if (!hasMoved) {
                            if (!latestUpdateValue(pctForX(downX))) {
                                view.performHaptic(HapticType.TICK)
                            }
                        }
                    } finally {
                        isPressed = false
                        latestOnDragStateChange(false)
                    }
                }
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = barAlpha }
                .clip(RoundedCornerShape(cornerRadius))
                .background(cardSurfaceColor)
                .border(1.dp, cardBorderColor, RoundedCornerShape(cornerRadius))
                .padding(start = 14.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        Icon(
            imageVector = icon,
            contentDescription = "Volume",
            tint = contentTint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        androidx.compose.foundation.Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            val trackH = 3.5.dp.toPx()
            val cy = size.height / 2f
            val leftX = 4.dp.toPx()
            val rightX = (size.width - 4.dp.toPx()).coerceAtLeast(leftX + 1f)
            val span = rightX - leftX
            val thumbX = leftX + (span * animatedPct)

            drawLine(
                color = inactiveTrackColor,
                start = Offset(leftX, cy),
                end = Offset(rightX, cy),
                strokeWidth = trackH,
                cap = StrokeCap.Round
            )

            if (animatedPct > 0.005f) {
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(accentColor, secondaryColor),
                        startX = leftX,
                        endX = thumbX
                    ),
                    start = Offset(leftX, cy),
                    end = Offset(thumbX, cy),
                    strokeWidth = trackH,
                    cap = StrokeCap.Round
                )
            }

            val glowR = if (isPressed) 11.dp.toPx() else 9.dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.72f),
                        secondaryColor.copy(alpha = 0.28f),
                        Color.Transparent
                    ),
                    center = Offset(thumbX, cy),
                    radius = glowR
                ),
                radius = glowR,
                center = Offset(thumbX, cy)
            )
            drawCircle(
                color = if (c.isDark) Color.White else accentColor,
                radius = if (isPressed) 6.dp.toPx() else 5.2.dp.toPx(),
                center = Offset(thumbX, cy)
            )
        }
        }
    }
}

// ─────────────────────────────────────────────────────────────────
// MUSIC VERTICAL GESTURE BAR COMPONENT (Brightness Edge HUD)
// ─────────────────────────────────────────────────────────────────
@Composable
private fun MusicVerticalGestureBar(
    icon: ImageVector,
    percentage: Float,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    pillHeight: androidx.compose.ui.unit.Dp = 248.dp,
    onDragStateChange: (Boolean) -> Unit = {}
) {
    val c = LocalAppColors.current
    val secondaryColor = c.accentGreen
    val view = androidx.compose.ui.platform.LocalView.current
    val clampedPct = percentage.coerceIn(0f, 1f)
    var isPressed by remember { mutableStateOf(false) }
    val idleAnimatedPct by animateFloatAsState(
        targetValue = clampedPct,
        animationSpec = spring(
            stiffness = Spring.StiffnessMediumLow,
            dampingRatio = Spring.DampingRatioNoBouncy
        ),
        label = "smoothMusicGesturePct"
    )
    // Track finger 1:1 while sliding; only animate smoothly when external events change value
    val animatedPct = if (isPressed) clampedPct else idleAnimatedPct

    val latestOnDragStateChange by rememberUpdatedState(onDragStateChange)
    val latestUpdateValue by rememberGestureSliderHapticUpdater(clampedPct, onValueChange)

    val pillWidth = 34.dp
    val cornerRadius = 17.dp

    // Track bounds aligned precisely with top icon padding and bottom canvas inset
    Box(
        modifier = modifier
            .width(44.dp)
            .height(pillHeight)
            .pointerInput(pillHeight) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val totalH = size.height.toFloat().coerceAtLeast(1f)
                    val trackTop = 45.dp.toPx()
                    val trackBottom = (totalH - 19.dp.toPx()).coerceAtLeast(trackTop + 1f)
                    val trackSpan = (trackBottom - trackTop).coerceAtLeast(1f)

                    fun pctForY(y: Float): Float =
                        (1f - ((y - trackTop) / trackSpan)).coerceIn(0f, 1f)

                    val downY = down.position.y
                    var hasMoved = false
                    isPressed = true
                    latestOnDragStateChange(true)

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break

                            val currentY = change.position.y
                            if (hasMoved || abs(currentY - downY) > 2f) {
                                hasMoved = true
                                latestUpdateValue(pctForY(currentY))
                                change.consume()
                            }
                        }

                        if (!hasMoved) {
                            if (!latestUpdateValue(pctForY(downY))) {
                                view.performHaptic(HapticType.TICK)
                            }
                        }
                    } finally {
                        isPressed = false
                        latestOnDragStateChange(false)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(pillWidth)
                .height(pillHeight)
                .shadow(
                    elevation = if (isPressed) 12.dp else 6.dp,
                    shape = RoundedCornerShape(cornerRadius),
                    ambientColor = Color.Black.copy(alpha = 0.45f),
                    spotColor = accentColor.copy(alpha = 0.40f)
                )
                .clip(RoundedCornerShape(cornerRadius))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0x6627345A),
                            Color(0x70171D34)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.12f)
                        )
                    ),
                    shape = RoundedCornerShape(cornerRadius)
                )
                .padding(top = 12.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "Volume",
                tint = Color.White.copy(alpha = 0.94f),
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.height(10.dp))
            androidx.compose.foundation.Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val trackW = 3.5.dp.toPx()
                val cx = size.width / 2f
                val topY = 5.dp.toPx()
                val bottomY = (size.height - 5.dp.toPx()).coerceAtLeast(topY + 1f)
                val span = bottomY - topY
                val thumbY = bottomY - (span * animatedPct)

                // Inactive background track
                drawLine(
                    color = Color.White.copy(alpha = 0.28f),
                    start = Offset(cx, topY),
                    end = Offset(cx, bottomY),
                    strokeWidth = trackW,
                    cap = StrokeCap.Round
                )

                // Active theme gradient fill
                if (animatedPct > 0.005f) {
                    drawLine(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                accentColor,
                                secondaryColor
                            ),
                            startY = thumbY,
                            endY = bottomY
                        ),
                        start = Offset(cx, thumbY),
                        end = Offset(cx, bottomY),
                        strokeWidth = trackW,
                        cap = StrokeCap.Round
                    )
                }

                // Glowing white circular thumb matching horizontal progress bar
                val glowR = if (isPressed) 11.dp.toPx() else 9.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.78f),
                            secondaryColor.copy(alpha = 0.30f),
                            Color.Transparent
                        ),
                        center = Offset(cx, thumbY),
                        radius = glowR
                    ),
                    radius = glowR,
                    center = Offset(cx, thumbY)
                )
                drawCircle(
                    color = Color.White,
                    radius = if (isPressed) 6.dp.toPx() else 5.2.dp.toPx(),
                    center = Offset(cx, thumbY)
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────
// VISUAL STYLE THEMES & PICKER DIALOG
// ─────────────────────────────────────────────────────────────────
data class VisualStyleOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

val visualStylesList = listOf(
    VisualStyleOption("CARD", "Compact Studio Card", "Rounded album artwork with blue-violet glow and clean controls", Icons.Rounded.CropPortrait),
    VisualStyleOption("SONIC_REACTOR", "Beat Reactive", "Smooth waveform rings and equalizer motion shaped by the song", Icons.Rounded.GraphicEq),
    VisualStyleOption("VINYL", "DJ Vinyl", "Interactive turntable, tonearm and seamless scratch control", Icons.Rounded.Album),
)

@Composable
private fun VisualStylePickerDialog(
    currentStyle: String,
    onSelectStyle: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(c.dropdownBg)
                .border(1.2.dp, c.glassBorder, RoundedCornerShape(24.dp))
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Player Design",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.textSecondary)
                }
            }
            Spacer(Modifier.height(14.dp))

            visualStylesList.forEach { option ->
                val isSelected = option.id.equals(currentStyle, ignoreCase = true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) c.accentBlue.copy(alpha = 0.18f) else Color.Transparent)
                        .border(
                            1.dp,
                            if (isSelected) c.accentBlue.copy(alpha = 0.6f) else Color.White.copy(0.06f),
                            RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            onSelectStyle(option.id)
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) c.accentBlue else Color.White.copy(0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            option.icon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = option.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSelected) c.accentBlue else c.textPrimary
                        )
                        Text(
                            text = option.subtitle,
                            fontSize = 11.sp,
                            color = c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isSelected) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = c.accentBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────
// EQUALIZER & AUDIO EFFECTS DIALOG
// ─────────────────────────────────────────────────────────────────
@Composable
private fun EqualizerDialog(
    enabled: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    selectedPreset: String,
    presets: List<MusicEqPreset>,
    bandLevels: List<Float>,
    bassStrength: Float,
    virtualizerStrength: Float,
    onPresetSelected: (MusicEqPreset) -> Unit,
    onBandChange: (Int, Float) -> Unit,
    onBassChange: (Float) -> Unit,
    onVirtualizerChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val bandFreqLabels = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(c.dropdownBg)
                .border(1.dp, c.glassBorder, RoundedCornerShape(26.dp))
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Equalizer, contentDescription = null, tint = c.accentBlue)
                    Spacer(Modifier.width(8.dp))
                    Text("5-Band Equalizer", color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.accentBlue)
                )
            }

            Spacer(Modifier.height(14.dp))

            // Presets Horizontal Row
            Text("PRESETS", color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(presets) { preset ->
                    val isSelected = selectedPreset == preset.name
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isSelected) c.accentBlue else c.glassBg)
                            .border(0.5.dp, c.glassBorder, CircleShape)
                            .clickable(enabled = enabled) { onPresetSelected(preset) }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            preset.name,
                            color = if (isSelected) c.onAccent else c.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Audiophile Bezier Frequency Curve Visualizer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(78.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.glassBg)
                    .border(1.dp, c.glassBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val midY = h / 2f

                    // Draw 0 dB baseline
                    drawLine(
                        color = Color.White.copy(alpha = 0.15f),
                        start = Offset(0f, midY),
                        end = Offset(w, midY),
                        strokeWidth = 1.dp.toPx()
                    )

                    // 5 band points
                    val points = mutableListOf<Offset>()
                    points.add(Offset(0f, midY))
                    val stepX = w / 4f
                    bandLevels.forEachIndexed { i, db ->
                        val norm = ((db.coerceIn(-10f, 10f) + 10f) / 20f).coerceIn(0f, 1f)
                        val y = h - (norm * (h - 16.dp.toPx()) + 8.dp.toPx())
                        val x = i * stepX
                        points.add(Offset(x, y))
                    }
                    points.add(Offset(w, midY))

                    // Build smooth cubic Bezier path
                    val curvePath = androidx.compose.ui.graphics.Path()
                    val fillPath = androidx.compose.ui.graphics.Path()

                    curvePath.moveTo(points[0].x, points[0].y)
                    fillPath.moveTo(points[0].x, h)
                    fillPath.lineTo(points[0].x, points[0].y)

                    for (i in 0 until points.size - 1) {
                        val p0 = points[i]
                        val p1 = points[i + 1]
                        val cx1 = p0.x + (p1.x - p0.x) / 2f
                        val cy1 = p0.y
                        val cx2 = p0.x + (p1.x - p0.x) / 2f
                        val cy2 = p1.y
                        curvePath.cubicTo(cx1, cy1, cx2, cy2, p1.x, p1.y)
                        fillPath.cubicTo(cx1, cy1, cx2, cy2, p1.x, p1.y)
                    }

                    fillPath.lineTo(w, h)
                    fillPath.close()

                    // Draw area fill under curve
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(c.accentBlue.copy(alpha = if (enabled) 0.38f else 0.1f), Color.Transparent)
                        )
                    )

                    // Draw smooth frequency curve stroke
                    drawPath(
                        path = curvePath,
                        color = if (enabled) c.accentBlue else c.textSecondary.copy(alpha = 0.4f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx())
                    )

                    // Draw dots on band levels
                    for (i in 1..5) {
                        val pt = points[i]
                        drawCircle(
                            color = if (enabled) c.accentBlue else c.textSecondary,
                            radius = 4.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 2.dp.toPx(),
                            center = pt
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // 5 Band Sliders
            Text("FREQUENCY BANDS", color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            bandLevels.forEachIndexed { index, gainDb ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        bandFreqLabels.getOrElse(index) { "Band $index" },
                        color = c.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.width(55.dp)
                    )
                    AppSlider(
                        value = gainDb,
                        onValueChange = { onBandChange(index, it) },
                        valueRange = -10f..10f,
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        accentColor = c.accentBlue
                    )
                    Text(
                        "${if (gainDb >= 0) "+" else ""}${gainDb.toInt()}dB",
                        color = c.textPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.width(42.dp),
                        textAlign = TextAlign.End
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Bass Boost & Virtualizer
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Bass Boost", color = c.textSecondary, fontSize = 12.sp)
                    AppSlider(
                        value = bassStrength,
                        onValueChange = onBassChange,
                        enabled = enabled,
                        accentColor = c.accentBlue
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("3D Virtualizer", color = c.textSecondary, fontSize = 12.sp)
                    AppSlider(
                        value = virtualizerStrength,
                        onValueChange = onVirtualizerChange,
                        enabled = enabled,
                        accentColor = c.accentBlue
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = c.accentBlue, contentColor = c.onAccent)
            ) {
                Text("Done")
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────
// QUEUE DIALOG
// ─────────────────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueDialog(
    queue: List<MusicItem>,
    currentSong: MusicItem?,
    isPlaying: Boolean,
    onSelectSong: (MusicItem) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val currentIndex = remember(queue, currentSong) {
        queue.indexOfFirst { it.id == currentSong?.id }.coerceAtLeast(0)
    }

    LaunchedEffect(Unit) {
        if (currentIndex > 0) {
            listState.scrollToItem((currentIndex - 2).coerceAtLeast(0))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.premiumGlass(),
        containerColor = Color.Transparent,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(c.textSecondary.copy(alpha = 0.4f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.75f)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = c.accentBlue)
                    Spacer(Modifier.width(8.dp))
                    Text("Up Next (${queue.size})", color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (currentSong != null) {
                        TextButton(
                            onClick = {
                                coroutineScope.launch {
                                    listState.animateScrollToItem((currentIndex - 1).coerceAtLeast(0))
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.MyLocation, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Current", color = c.accentBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.textSecondary)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(queue, key = { "queue_${it.id}" }) { song ->
                    val isCurrent = song.id == currentSong?.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isCurrent) c.accentBlue.copy(alpha = 0.18f) else Color.Transparent)
                            .border(0.5.dp, if (isCurrent) c.accentBlue.copy(alpha = 0.4f) else Color.Transparent, RoundedCornerShape(12.dp))
                            .clickable { onSelectSong(song) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MusicAlbumArtImage(
                            artUri = song.albumArtUri,
                            iconSize = 18.dp,
                            seedText = song.title + song.artist,
                            modifier = Modifier.size(42.dp).clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                song.title,
                                color = if (isCurrent) c.accentBlue else c.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                song.artist,
                                color = c.textSecondary,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isCurrent) {
                            BeatVisualizer(isPlaying = isPlaying, barCount = 4, height = 18.dp, withReflection = false)
                        } else {
                            Text(formatTime(song.duration), color = c.textSecondary.copy(alpha = 0.7f), fontSize = 11.5.sp)
                        }
                        Spacer(Modifier.width(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val idx = queue.indexOf(song)
                                    if (idx > 0) {
                                        MusicService.reorderQueue(idx, idx - 1)
                                    }
                                },
                                enabled = queue.indexOf(song) > 0,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "Move Up",
                                    tint = if (queue.indexOf(song) > 0) c.textSecondary else c.textSecondary.copy(alpha = 0.25f),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    val idx = queue.indexOf(song)
                                    if (idx < queue.size - 1) {
                                        MusicService.reorderQueue(idx, idx + 1)
                                    }
                                },
                                enabled = queue.indexOf(song) < queue.size - 1,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Move Down",
                                    tint = if (queue.indexOf(song) < queue.size - 1) c.textSecondary else c.textSecondary.copy(alpha = 0.25f),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────
// SLEEP TIMER DIALOG
// ─────────────────────────────────────────────────────────────────
@Composable
private fun SleepTimerDialog(
    currentRemainingSeconds: Int,
    onSetTimer: (Int) -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val view = androidx.compose.ui.platform.LocalView.current
    val options = listOf(15, 30, 45, 60, 90)

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(c.dropdownBg)
                .border(1.dp, c.glassBorder, RoundedCornerShape(26.dp))
                .padding(22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = c.accentBlue)
                Spacer(Modifier.width(8.dp))
                Text("Sleep Timer", color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Text("Music will automatically pause when the timer expires.", color = c.textSecondary, fontSize = 12.sp)

            Spacer(Modifier.height(18.dp))

            options.forEach { mins ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.glassBg)
                        .clickable { 
                            view.performHaptic(HapticType.MEDIUM)
                            onSetTimer(mins) 
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("$mins minutes", color = c.textPrimary, fontSize = 14.sp)
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
                }
            }

            if (currentRemainingSeconds > 0) {
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onCancelTimer,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red.copy(0.8f), contentColor = Color.White)
                ) {
                    Text("Turn Off Timer")
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────
// SONG INFO DIALOG
// ─────────────────────────────────────────────────────────────────
@Composable
private fun SongInfoDialog(song: MusicItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    RichSongInfoDialog(
        song = song,
        onShare = {
            val isRemote = song.path.startsWith("https://", ignoreCase = true) ||
                song.path.startsWith("http://", ignoreCase = true)
            val sendIntent = if (isRemote) {
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, song.title)
                    putExtra(Intent.EXTRA_TEXT, "${song.title} - ${song.artist}\n${song.path}")
                }
            } else {
                Intent(Intent.ACTION_SEND).apply {
                    type = "audio/*"
                    putExtra(Intent.EXTRA_STREAM, song.uri)
                    putExtra(Intent.EXTRA_TEXT, "${song.title} - ${song.artist}")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            context.startActivity(Intent.createChooser(sendIntent, "Share Song"))
        },
        onDismiss = onDismiss
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SongActionMenuSheet(
    song: MusicItem,
    isFavorite: Boolean,
    isOnlineTrack: Boolean = false,
    downloadState: com.example.ymediaplayer.data.online.SongDownloadState? = null,
    isDownloaded: Boolean = false,
    onDownload: () -> Unit = {},
    onPlayNext: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    onOpenInExplorer: () -> Unit,
    onSearchInBrowser: () -> Unit,
    onSearchOnYoutube: () -> Unit,
    onSetAsRingtone: () -> Unit,
    onCopyInfo: () -> Unit,
    onDelete: () -> Unit,
    onViewDetails: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.premiumGlass(),
        containerColor = Color.Transparent,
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
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MusicAlbumArtImage(
                    artUri = song.albumArtUri,
                    iconSize = 24.dp,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = c.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "${song.artist} • ${formatTime(song.duration)}",
                        color = c.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = c.glassBorder, thickness = 0.8.dp)
            Spacer(Modifier.height(8.dp))

            val menuContext = LocalContext.current
            val isSpeakerForced by remember { com.example.ymediaplayer.player.AudioOutputController.forceSpeakerOutput }
            val hasEarphones by remember { com.example.ymediaplayer.player.AudioOutputController.earphonesConnected }
            LaunchedEffect(Unit) {
                com.example.ymediaplayer.player.AudioOutputController.refreshConnectionState(menuContext)
            }
            ActionMenuItem(
                icon = if (isSpeakerForced) Icons.Rounded.Headphones else Icons.AutoMirrored.Rounded.VolumeUp,
                tint = c.accentBlue,
                title = if (isSpeakerForced) "Switch Audio to Earphones" else "Switch Audio to Phone Speaker",
                subtitle = when {
                    isSpeakerForced -> "Playing on Phone Speaker · Single tap for Earphones"
                    hasEarphones -> "Playing on Earphones · Single tap for Phone Speaker"
                    else -> "Switch media audio between Earphones & Phone Speaker"
                },
                onClick = {
                    val nowSpeaker = MusicService.toggleAudioOutputRoute(menuContext)
                    Toast.makeText(
                        menuContext,
                        if (nowSpeaker) "Switched output to Phone Speaker" else "Switched output to Earphones",
                        Toast.LENGTH_SHORT
                    ).show()
                    onDismiss()
                }
            )

            if (isOnlineTrack) {
                val isDlNow = downloadState?.status == com.example.ymediaplayer.data.online.SongDownloadStatus.DOWNLOADING
                val isDlDone = isDownloaded || downloadState?.status == com.example.ymediaplayer.data.online.SongDownloadStatus.COMPLETED
                ActionMenuItem(
                    icon = if (isDlDone) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                    tint = if (isDlDone) c.accentGreen else c.accentBlue,
                    title = when {
                        isDlNow -> "Downloading (${(downloadState.progress * 100f).toInt().coerceIn(0, 99)}%)"
                        isDlDone -> "Downloaded in Offline Music"
                        else -> "Download Song"
                    },
                    subtitle = if (isDlDone) "Saved in Downloads/AllRounderPlayer/Offline Music"
                        else "Save track to Downloads/AllRounderPlayer/Offline Music",
                    onClick = {
                        if (!isDlNow) onDownload()
                    }
                )
            }

            ActionMenuItem(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                title = "Play Next",
                subtitle = "Queue this song after the current track",
                onClick = onPlayNext
            )

            ActionMenuItem(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                title = "Add to Playlist",
                subtitle = "Save to custom playlists",
                onClick = onAddToPlaylist
            )

            ActionMenuItem(
                icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                tint = if (isFavorite) Color(0xFFFF4D6D) else null,
                title = if (isFavorite) "Remove from Favorites" else "Add to Favorites",
                subtitle = if (isFavorite) "Liked track" else "Save to your Favorites list",
                onClick = onToggleFavorite
            )

            ActionMenuItem(
                icon = Icons.Rounded.FolderOpen,
                title = "Open in File Explorer",
                subtitle = "Locate audio file in device storage",
                onClick = onOpenInExplorer
            )

            ActionMenuItem(
                icon = Icons.Rounded.Language,
                title = "Search in Browser",
                subtitle = "Find lyrics, artist & song on web",
                onClick = onSearchInBrowser
            )

            ActionMenuItem(
                icon = Icons.Rounded.SmartDisplay,
                title = "Search on YouTube",
                subtitle = "Watch music video or live performance",
                onClick = onSearchOnYoutube
            )

            ActionMenuItem(
                icon = Icons.Rounded.NotificationsActive,
                title = "Set as Phone Ringtone",
                subtitle = "Use track as default ringtone",
                onClick = onSetAsRingtone
            )

            ActionMenuItem(
                icon = Icons.Rounded.ContentCopy,
                title = "Copy Track Info",
                subtitle = "Copy title, artist, and path to clipboard",
                onClick = onCopyInfo
            )

            ActionMenuItem(
                icon = Icons.Rounded.Share,
                title = "Share Track",
                subtitle = "Send audio file to friends",
                onClick = onShare
            )

            ActionMenuItem(
                icon = Icons.Rounded.Info,
                title = "Track Details",
                subtitle = "View file specs and metadata",
                onClick = onViewDetails
            )

            ActionMenuItem(
                icon = Icons.Rounded.Delete,
                tint = Color(0xFFE53935),
                title = "Delete this Music",
                subtitle = "Permanently remove audio file from device",
                onClick = onDelete
            )

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ActionMenuItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color? = null,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint ?: c.accentBlue,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = c.textSecondary, fontSize = 11.sp)
        }
    }
}

@Composable
private fun CreatePlaylistDialog(
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    var name by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(c.dropdownBg)
                .border(1.dp, c.glassBorder, RoundedCornerShape(26.dp))
                .padding(22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = c.accentBlue)
                Spacer(Modifier.width(8.dp))
                Text("New Playlist", color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Playlist name...", color = c.textSecondary) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.accentBlue,
                    unfocusedBorderColor = c.glassBorder,
                    focusedTextColor = c.textPrimary,
                    unfocusedTextColor = c.textPrimary
                )
            )
            Spacer(Modifier.height(18.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Cancel", color = c.textSecondary)
                }
                Button(
                    onClick = { if (name.isNotBlank()) onCreate(name.trim()) },
                    enabled = name.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accentBlue, contentColor = c.onAccent),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Create")
                }
            }
        }
    }
}

@Composable
private fun AddToPlaylistDialog(
    song: MusicItem,
    playlists: Map<String, List<String>>,
    onSelectPlaylist: (String) -> Unit,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.6f)
                .clip(RoundedCornerShape(26.dp))
                .background(c.dropdownBg)
                .border(1.dp, c.glassBorder, RoundedCornerShape(26.dp))
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = c.accentBlue)
                    Spacer(Modifier.width(8.dp))
                    Text("Add to Playlist", color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.textSecondary)
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        onDismiss()
                        onCreateNew()
                    }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text("Create New Playlist", color = c.accentBlue, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }

            HorizontalDivider(color = c.glassBorder, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 4.dp))

            if (playlists.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No playlists yet", color = c.textSecondary, fontSize = 13.sp)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(playlists.keys.toList()) { plName ->
                        val count = playlists[plName]?.size ?: 0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectPlaylist(plName) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(plName, color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text("$count tracks", color = c.textSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val c = LocalAppColors.current
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = c.textPrimary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

// ─────────────────────────────────────────────────────────────────
// BEAT VISUALIZER
// ─────────────────────────────────────────────────────────────────
private val spectrumColors = listOf(
    Color(0xFF7C3AED), Color(0xFF6D28D9), Color(0xFF2563EB), Color(0xFF0891B2),
    Color(0xFF059669), Color(0xFF65A30D), Color(0xFFF59E0B), Color(0xFFEA580C),
    Color(0xFFDC2626), Color(0xFFDB2777), Color(0xFF7C3AED)
)

private fun spectrumColor(fraction: Float): Color {
    val scaled = fraction * (spectrumColors.size - 1)
    val lo = scaled.toInt().coerceIn(0, spectrumColors.size - 2)
    val hi = lo + 1
    val t = scaled - lo
    val a = spectrumColors[lo]
    val b = spectrumColors[hi]
    return Color(
        red   = a.red   + (b.red   - a.red)   * t,
        green = a.green + (b.green - a.green) * t,
        blue  = a.blue  + (b.blue  - a.blue)  * t
    )
}

@Composable
fun BeatVisualizer(
    isPlaying: Boolean,
    barCount: Int = 24,
    height: Dp = 64.dp,
    withReflection: Boolean = true,
    barWidthDp: Dp = 5.dp,
    gapDp: Dp = 3.dp
) {
    // Sample audio in the frame loop; spectrum updates should redraw the bars,
    // without recomposing every library row that hosts this visualizer.
    val bandState = com.example.ymediaplayer.service.AudioReactor.bands
    val latestPlaying by rememberUpdatedState(isPlaying)
    val smoothBars = remember(barCount) { FloatArray(barCount) { 0.08f } }
    var barTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isPlaying, barCount) {
        var lastNs = 0L
        var idleFrames = 0
        while (isActive) {
            if (!latestPlaying && idleFrames >= 24) break
            withFrameNanos { ns ->
                val dt = if (lastNs == 0L) 0.016f else ((ns - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNs = ns
                val rate = 1f - kotlin.math.exp(-9.5f * dt)
                val bands = bandState.value
                for (i in 0 until barCount) {
                    val fraction = if (barCount > 1) i.toFloat() / (barCount - 1) else 0.5f
                    val floatIdx = fraction * (bands.size - 1)
                    val lo = floatIdx.toInt().coerceIn(0, bands.lastIndex)
                    val hi = (lo + 1).coerceIn(0, bands.lastIndex)
                    val interp = bands[lo] + (bands[hi] - bands[lo]) * (floatIdx - lo)
                    val target = if (latestPlaying) interp.coerceIn(0.10f, 0.96f) else 0.06f
                    smoothBars[i] = smoothBars[i] + (target - smoothBars[i]) * rate
                }
                if (latestPlaying) idleFrames = 0 else idleFrames++
                barTick++
            }
        }
    }

    val totalHeight = if (withReflection) height * 1.55f else height
    val totalWidth = (barWidthDp * barCount) + (gapDp * (barCount - 1).coerceAtLeast(0))

    Canvas(
        modifier = Modifier
            .width(totalWidth)
            .height(totalHeight)
    ) {
        barTick
        val barWidthPx = barWidthDp.toPx()
        val gapPx = gapDp.toPx()
        val mainHeightPx = height.toPx()
        val corner = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)

        for (i in 0 until barCount) {
            val fraction = if (barCount > 1) i.toFloat() / (barCount - 1) else 0.5f
            val barColor = spectrumColor(fraction)
            val amp = smoothBars[i].coerceIn(0.06f, 1f)
            val barH = mainHeightPx * amp
            val x = i * (barWidthPx + gapPx)
            val topY = mainHeightPx - barH

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.88f),
                        barColor,
                        barColor.copy(alpha = 0.72f)
                    ),
                    startY = topY,
                    endY = mainHeightPx
                ),
                topLeft = Offset(x, topY),
                size = Size(barWidthPx, barH),
                cornerRadius = corner
            )

            if (withReflection) {
                val reflH = (barH * 0.34f).coerceAtLeast(3.dp.toPx())
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            barColor.copy(alpha = 0.26f),
                            Color.Transparent
                        ),
                        startY = mainHeightPx + 2.dp.toPx(),
                        endY = mainHeightPx + 2.dp.toPx() + reflH
                    ),
                    topLeft = Offset(x, mainHeightPx + 2.dp.toPx()),
                    size = Size(barWidthPx, reflH),
                    cornerRadius = corner
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────
// MUSIC SEEKBAR
// ─────────────────────────────────────────────────────────────────
@Composable
private fun MusicSeekBar(
    currentPosition: Long,
    duration: Long,
    isPlaying: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var isDragging by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(currentPosition.toFloat()) }
    var smoothPosition by remember { mutableFloatStateOf(currentPosition.toFloat()) }
    var pendingSeekPosition by remember { mutableStateOf<Long?>(null) }

    var lastSyncPos by remember { mutableFloatStateOf(currentPosition.toFloat()) }
    var lastSyncTime by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    val latestOnSeek by rememberUpdatedState(onSeek)
    val latestIsPlaying by rememberUpdatedState(isPlaying)

    LaunchedEffect(currentPosition, isPlaying, pendingSeekPosition) {
        val seekTarget = pendingSeekPosition
        if (seekTarget != null && kotlin.math.abs(currentPosition - seekTarget) > 1_000L) {
            return@LaunchedEffect
        }
        if (seekTarget != null) pendingSeekPosition = null
        if (!isDragging) {
            val drift = kotlin.math.abs(currentPosition - smoothPosition)
            // Avoid snapping backwards slightly on periodic polling ticks while playing smoothly.
            if (!isPlaying || drift > 450f || currentPosition < 400L) {
                lastSyncPos = currentPosition.toFloat()
                lastSyncTime = android.os.SystemClock.elapsedRealtime()
                smoothPosition = currentPosition.toFloat()
            }
        }
    }

    LaunchedEffect(pendingSeekPosition) {
        val seekTarget = pendingSeekPosition ?: return@LaunchedEffect
        delay(2_200L)
        if (pendingSeekPosition == seekTarget) {
            pendingSeekPosition = null
        }
    }

    // 60fps / 120fps continuous frame clock for silky smooth progress motion
    LaunchedEffect(isPlaying, duration) {
        if (!isPlaying || duration <= 0) return@LaunchedEffect
        while (isActive) {
            withFrameMillis { _ ->
                if (!isDragging && pendingSeekPosition == null && latestIsPlaying) {
                    val elapsed = (android.os.SystemClock.elapsedRealtime() - lastSyncTime).coerceAtLeast(0L)
                    val interpolated = (lastSyncPos + elapsed).coerceIn(0f, duration.toFloat().coerceAtLeast(1f))
                    smoothPosition = interpolated
                }
            }
        }
    }

    val c = LocalAppColors.current
    val maxDur = duration.toFloat().coerceAtLeast(1f)

    val currentDisplayValue = when {
        isDragging -> scrubPosition.coerceIn(0f, maxDur)
        pendingSeekPosition != null -> pendingSeekPosition!!.toFloat().coerceIn(0f, maxDur)
        else -> smoothPosition.coerceIn(0f, maxDur)
    }
    val fraction = (currentDisplayValue / maxDur).coerceIn(0f, 1f)

    val view = androidx.compose.ui.platform.LocalView.current

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .pointerInput(duration) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val padPx = 8.dp.toPx()
                        val span = (size.width.toFloat() - padPx * 2f).coerceAtLeast(1f)
                        fun posForX(x: Float): Float =
                            (((x - padPx) / span).coerceIn(0f, 1f)) * maxDur

                        isDragging = true
                        scrubPosition = posForX(down.position.x)

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) break
                                scrubPosition = posForX(change.position.x)
                                change.consume()
                            }
                        } finally {
                            val targetPosition = scrubPosition.toLong().coerceIn(0L, duration.coerceAtLeast(0L))
                            isDragging = false
                            pendingSeekPosition = targetPosition
                            smoothPosition = targetPosition.toFloat()
                            lastSyncPos = targetPosition.toFloat()
                            lastSyncTime = android.os.SystemClock.elapsedRealtime()
                            latestOnSeek(targetPosition)
                            view.performHaptic(HapticType.LIGHT)
                        }
                    }
                }
        ) {
            val padPx = 8.dp.toPx()
            val startX = padPx
            val endX = (size.width - padPx).coerceAtLeast(startX + 1f)
            val cy = size.height / 2f
            val trackStroke = 3.6.dp.toPx()
            val thumbX = startX + (endX - startX) * fraction

            // Inactive background track
            drawLine(
                color = if (c.isDark) Color.White.copy(alpha = 0.22f) else Color(0xFFE2E8F0),
                start = Offset(startX, cy),
                end = Offset(endX, cy),
                strokeWidth = trackStroke,
                cap = StrokeCap.Round
            )

            // Active VIBGYOR theme gradient fill
            if (fraction > 0.002f) {
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(c.accentGreen, c.accentBlue),
                        startX = startX,
                        endX = thumbX.coerceAtLeast(startX + 1f)
                    ),
                    start = Offset(startX, cy),
                    end = Offset(thumbX, cy),
                    strokeWidth = trackStroke,
                    cap = StrokeCap.Round
                )
            }

            // Glowing white thumb
            val glowR = if (isDragging) 11.5.dp.toPx() else 9.dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        c.accentBlue.copy(alpha = 0.78f),
                        c.accentGreen.copy(alpha = 0.30f),
                        Color.Transparent
                    ),
                    center = Offset(thumbX, cy),
                    radius = glowR
                ),
                radius = glowR,
                center = Offset(thumbX, cy)
            )
            drawCircle(
                color = Color.White,
                radius = if (isDragging) 6.8.dp.toPx() else 5.5.dp.toPx(),
                center = Offset(thumbX, cy)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                formatTime(currentDisplayValue.toLong()),
                color = if (c.isDark) Color.White.copy(0.85f) else Color(0xFF475569),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                formatTime(duration),
                color = if (c.isDark) Color.White.copy(0.7f) else Color(0xFF64748B),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────
// MUSIC ALBUM ART — a quiet placeholder keeps scrolling libraries idle between gestures.
// ─────────────────────────────────────────────────────────────────
@Composable
private fun FallbackMusicNoteIcon(
    iconSize: androidx.compose.ui.unit.Dp,
    seedText: String = ""
) {
    val (colors, glyphColor) = remember(seedText) { getProceduralPalette(seedText) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(iconSize * 1.7f)
                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
        )
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = glyphColor.copy(alpha = 0.9f),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun MusicAlbumArtImage(
    artUri: android.net.Uri?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    iconSize: androidx.compose.ui.unit.Dp = 36.dp,
    seedText: String = "",
    highQuality: Boolean = false
) {
    val context = LocalContext.current
    val request = remember(context, artUri, highQuality) {
        // Artwork rows are recycled while scrolling. Disabling per-item
        // crossfades prevents a burst of animation work on the UI thread.
        ImageRequest.Builder(context)
            .data(artUri)
            .apply {
                if (highQuality) size(coil3.size.Size.ORIGINAL)
            }
            .crossfade(false)
            .build()
    }
    Box(modifier = modifier) {
        FallbackMusicNoteIcon(iconSize = iconSize, seedText = seedText)
        if (artUri != null) {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────
// KARAOKE SYNCED LYRICS VIEW (Live Auto-Scrolling LRC Lyrics)
// ─────────────────────────────────────────────────────────────────
@Composable
private fun KaraokeSyncedLyricsView(
    song: MusicItem,
    currentPosition: Long,
    onSeek: (Long) -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var lyrics by remember(song.id) { mutableStateOf<SongLyrics?>(null) }
    var isLoading by remember(song.id) { mutableStateOf(true) }

    LaunchedEffect(song.id) {
        isLoading = true
        lyrics = LrclibLyricsManager.getLyrics(
            context = context,
            title = song.title,
            artist = song.artist,
            durationSeconds = (song.duration / 1000).toInt()
        )
        isLoading = false
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xDD0D0E15))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    color = accentColor,
                    modifier = Modifier.size(30.dp),
                    strokeWidth = 2.5.dp
                )
                Text(
                    text = "Fetching synced lyrics...",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else if (lyrics == null || (lyrics?.lines.isNullOrEmpty() && lyrics?.plainLyrics.isNullOrBlank())) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Rounded.MusicOff,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.4f),
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = "No synced lyrics found for this track",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${song.title} • ${song.artist}",
                    color = Color.White.copy(alpha = 0.35f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else if (lyrics!!.isSynced) {
            val lines = lyrics!!.lines
            val activeIndex = remember(currentPosition, lines) {
                lines.indexOfLast { it.timeMs <= currentPosition }.coerceAtLeast(0)
            }

            LaunchedEffect(activeIndex) {
                if (activeIndex in lines.indices) {
                    listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 40.dp)
            ) {
                itemsIndexed(lines, key = { idx, line -> "line_${idx}_${line.timeMs}" }) { idx, line ->
                    val isActive = idx == activeIndex
                    val isPast = idx < activeIndex
                    val lineAlpha by animateFloatAsState(
                        targetValue = if (isActive) 1f else if (isPast) 0.35f else 0.45f,
                        animationSpec = tween(220),
                        label = "lineAlpha"
                    )
                    val lineScale by animateFloatAsState(
                        targetValue = if (isActive) 1.05f else 1.0f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "lineScale"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = lineScale
                                scaleY = lineScale
                                alpha = lineAlpha
                            }
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isActive) accentColor.copy(alpha = 0.15f) else Color.Transparent)
                            .clickable { onSeek(line.timeMs) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = line.text,
                            color = if (isActive) Color.White else Color.White.copy(alpha = 0.7f),
                            fontSize = if (isActive) 18.sp else 14.5.sp,
                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Normal,
                            lineHeight = 22.sp
                        )
                    }
                }
            }
        } else {
            val plain = lyrics!!.plainLyrics ?: ""
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 16.dp)
            ) {
                items(plain.lines()) { lineText ->
                    Text(
                        text = lineText,
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
            }
        }
    }
}
