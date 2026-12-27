package com.example.ymediaplayer.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.example.ymediaplayer.AppRoot
import com.example.ymediaplayer.data.MusicItem
import com.example.ymediaplayer.data.VideoFolder
import com.example.ymediaplayer.data.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class UserFixesRegressionTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun musicPlayerHidesSpeedAndCyclesRepeatFromOneToAllToOff() {
        var repeatMode by mutableIntStateOf(Player.REPEAT_MODE_OFF)
        val song = MusicItem(1L, Uri.parse("content://media/external/audio/media/1"), "Track One", "Artist", "Album", 1L, 180_000L, 1024L)

        rule.setContent {
            AppRoot {
                FullScreenMusicPlayer(
                    song = song,
                    isPlaying = false,
                    currentPosition = 12_000L,
                    duration = 180_000L,
                    isShuffle = false,
                    repeatMode = repeatMode,
                    artworkStyle = "CARD",
                    sleepTimerSecondsRemaining = 0,
                    isFavorite = false,
                    onPlayPause = {},
                    onNext = {},
                    onPrev = {},
                    onSeek = {},
                    onToggleShuffle = {},
                    onToggleRepeat = {
                        repeatMode = when (repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
                            else -> Player.REPEAT_MODE_OFF
                        }
                    },
                    onToggleArtworkStyle = {},
                    onFavoriteToggle = {},
                    onOpenQueue = {},
                    onOpenSleepTimer = {},
                    onOpenSongInfo = {},
                    onClose = {}
                )
            }
        }

        assertTrue("Music player must not show Speed control", rule.onAllNodesWithText("Speed").fetchSemanticsNodes().isEmpty())
        assertTrue("Music player must not show speed value pill", rule.onAllNodesWithText("1.0x").fetchSemanticsNodes().isEmpty())

        rule.onNodeWithText("Repeat").assertIsDisplayed()
        rule.onNodeWithContentDescription("Repeat").performClick()
        rule.onNodeWithText("Repeat 1").assertIsDisplayed()
        assertEquals(Player.REPEAT_MODE_ONE, repeatMode)

        rule.onNodeWithContentDescription("Repeat").performClick()
        rule.onNodeWithText("Repeat All").assertIsDisplayed()
        assertEquals(Player.REPEAT_MODE_ALL, repeatMode)

        rule.onNodeWithContentDescription("Repeat").performClick()
        rule.onNodeWithText("Repeat").assertIsDisplayed()
        assertEquals(Player.REPEAT_MODE_OFF, repeatMode)
    }

    @Test
    fun doubleTappingArtworkLikesCurrentSongAcrossSongChangesAndVinylMode() {
        val song1 = MusicItem(101L, Uri.parse("content://media/external/audio/media/101"), "First Song", "Artist A", "Album A", 10L, 180_000L, 1024L)
        val song2 = MusicItem(202L, Uri.parse("content://media/external/audio/media/202"), "Second Song", "Artist B", "Album B", 20L, 180_000L, 1024L)
        val song3 = MusicItem(303L, Uri.parse("content://media/external/audio/media/303"), "Vinyl Song", "Artist C", "Album C", 30L, 180_000L, 1024L)

        var activeSong by mutableStateOf(song1)
        var style by mutableStateOf("CARD")
        val favorites = mutableStateListOf<Long>()

        rule.setContent {
            AppRoot {
                FullScreenMusicPlayer(
                    song = activeSong,
                    isPlaying = false,
                    currentPosition = 0L,
                    duration = 180_000L,
                    isShuffle = false,
                    repeatMode = Player.REPEAT_MODE_OFF,
                    artworkStyle = style,
                    sleepTimerSecondsRemaining = 0,
                    isFavorite = favorites.contains(activeSong.id),
                    onPlayPause = {},
                    onNext = {},
                    onPrev = {},
                    onSeek = {},
                    onToggleShuffle = {},
                    onToggleRepeat = {},
                    onToggleArtworkStyle = {},
                    onFavoriteToggle = {
                        if (favorites.contains(activeSong.id)) favorites.remove(activeSong.id)
                        else favorites.add(activeSong.id)
                    },
                    onOpenQueue = {},
                    onOpenSleepTimer = {},
                    onOpenSongInfo = {},
                    onClose = {}
                )
            }
        }

        // Double-tap first song in CARD style
        rule.onNodeWithTag("music_player_artwork").performTouchInput { doubleClick() }
        rule.runOnIdle { assertEquals(listOf(101L), favorites.toList()) }

        // Switch song while keeping CARD artworkStyle (previously captured stale song1 / isFavorite=true!)
        rule.runOnIdle { activeSong = song2 }
        rule.waitForIdle()
        rule.onNodeWithTag("music_player_artwork").performTouchInput { doubleClick() }
        rule.runOnIdle { assertEquals(listOf(101L, 202L), favorites.toList()) }

        // Double-tapping an already-liked song keeps it saved in favorites rather than unliking
        rule.onNodeWithTag("music_player_artwork").performTouchInput { doubleClick() }
        rule.runOnIdle { assertEquals(listOf(101L, 202L), favorites.toList()) }

        // Switch to VINYL mode and third song, double-tap off-center
        rule.runOnIdle {
            activeSong = song3
            style = "VINYL"
        }
        rule.waitForIdle()
        rule.onNodeWithTag("music_player_artwork").performTouchInput {
            val offset = androidx.compose.ui.geometry.Offset(centerX + width * 0.2f, centerY)
            doubleClick(position = offset)
        }
        rule.runOnIdle { assertEquals(listOf(101L, 202L, 303L), favorites.toList()) }
    }

    @Test
    fun bottomSwitchBackdropStaysNeutralAcrossThemes() {
        val neutralTint = neutralHomeBackdropTint(isDark = true, baseBackground = Color(0xFF0E1015))
        rule.setContent {
            val layer = rememberGraphicsLayer()
            Box(Modifier.size(240.dp).testTag("neutral-backdrop-scene")) {
                Box(
                    Modifier
                        .matchParentSize()
                        .homeBackdropSource(layer)
                        .background(Color(0xFF1A1A1A))
                )
                HomeNavigationBackdrop(
                    source = layer,
                    sourcePosition = Offset.Zero,
                    tint = neutralTint,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(80.dp)
                )
            }
        }
        rule.waitForIdle()
        val pixels = rule.onNodeWithTag("neutral-backdrop-scene").captureToImage().toPixelMap()
        val sample = pixels[pixels.width / 2, (pixels.height * 0.90f).toInt()]
        val maxChromaDiff = maxOf(
            kotlin.math.abs(sample.red - sample.green),
            kotlin.math.abs(sample.green - sample.blue),
            kotlin.math.abs(sample.red - sample.blue)
        )
        assertTrue("Bottom blur under switch pill must remain color-neutral: $sample", maxChromaDiff < 0.03f)
    }

    @Test
    fun videoTopAnchorKeepsShelvesVisibleOnStartAndRestoresScrolledFolderAfterReturn() {
        HomeVideoScrollMemory.reset()
        val dummyVideo = VideoItem(
            id = 1L,
            uri = Uri.parse("content://media/external/video/media/1"),
            title = "Sample",
            duration = 10_000L,
            size = 1024L,
            bucketId = "b1",
            bucketName = "Camera",
            relativePath = "DCIM/Camera",
            dateAdded = 100L
        )
        val folders = (1..35).map { i ->
            VideoFolder(id = "b$i", name = "Video Folder $i", videos = listOf(dummyVideo.copy(id = i.toLong())))
        }
        var showScreen by mutableStateOf(true)
        var showAsyncShelves by mutableStateOf(false)
        lateinit var activeState: androidx.compose.foundation.lazy.LazyListState
        lateinit var testScope: kotlinx.coroutines.CoroutineScope

        rule.setContent {
            if (showScreen) {
                val listState = rememberLazyListState()
                activeState = listState
                testScope = rememberCoroutineScope()
                LaunchedEffect(folders, showAsyncShelves) {
                    if (HomeVideoScrollMemory.pendingRestoreOnReturn) {
                        val keys = resolveVideoListItemKeys(
                            displayFolders = folders,
                            hasRecentlyAdded = showAsyncShelves,
                            hasContinueWatching = showAsyncShelves,
                            isGridView = false
                        )
                        val (idx, off) = resolveRestoredScrollTarget(
                            HomeVideoScrollMemory.savedAnchorKey,
                            HomeVideoScrollMemory.savedIndex,
                            HomeVideoScrollMemory.savedOffset,
                            keys
                        )
                        HomeVideoScrollMemory.clearPendingRestore()
                        listState.scrollToItem(idx, off)
                    }
                }
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    item(key = "video_top_anchor") { Spacer(Modifier.height(1.dp)) }
                    if (showAsyncShelves) {
                        item(key = "hdr_recent") { Box(Modifier.height(80.dp)) { Text("RECENTLY ADDED") } }
                        item(key = "row_recent") { Box(Modifier.height(100.dp)) { Text("RECENT ROW") } }
                        item(key = "hdr_cw") { Box(Modifier.height(100.dp)) { Text("CONTINUE WATCHING") } }
                    }
                    item(key = "hdr_folders") { Box(Modifier.height(48.dp)) { Text("35 FOLDERS") } }
                    items(folders, key = { "folder_${it.id}" }) { folder ->
                        Box(Modifier.height(72.dp)) { Text(folder.name) }
                    }
                }
            }
        }

        // Async shelves appearing later must not scroll past RECENTLY ADDED down onto FOLDERS
        rule.runOnIdle { showAsyncShelves = true }
        rule.waitForIdle()
        rule.onNodeWithText("RECENTLY ADDED").assertIsDisplayed()
        assertEquals(0, activeState.firstVisibleItemIndex)

        // Scroll to Folder 14, save navigation scroll state, simulate opening & closing FolderDetail
        val folder14Idx = resolveVideoListItemKeys(folders, true, true, false).indexOf("folder_b14")
        rule.runOnIdle {
            testScope.launch { activeState.scrollToItem(folder14Idx, 12) }
        }
        rule.waitForIdle()
        rule.runOnIdle {
            HomeVideoScrollMemory.saveForNavigation(activeState, folders)
            showScreen = false
        }
        rule.waitForIdle()
        rule.runOnIdle { showScreen = true }
        rule.waitForIdle()

        rule.onNodeWithText("Video Folder 14").assertIsDisplayed()
        assertEquals(folder14Idx, activeState.firstVisibleItemIndex)
        assertEquals(12, activeState.firstVisibleItemScrollOffset)
        HomeVideoScrollMemory.reset()
    }

    @Test
    fun musicPlayerHasRightVerticalVolumeGestureBarSystemBrightnessAndVibrateTile() {
        var style by mutableStateOf("CARD")
        val song = MusicItem(
            id = 91L,
            uri = Uri.EMPTY,
            title = "Very Long Melodic Song Title Checking Extra Horizontal Room",
            artist = "Artist Name",
            album = "Studio Album",
            albumId = -1L,
            duration = 210_000L,
            size = 5120L
        )
        rule.setContent {
            AppRoot {
                FullScreenMusicPlayer(
                    song = song,
                    isPlaying = false,
                    currentPosition = 45_000L,
                    duration = 210_000L,
                    isShuffle = false,
                    repeatMode = Player.REPEAT_MODE_OFF,
                    artworkStyle = style,
                    sleepTimerSecondsRemaining = 0,
                    isFavorite = false,
                    soundMode = MusicSoundMode.VOCAL_BOOST,
                    onPlayPause = {},
                    onNext = {},
                    onPrev = {},
                    onSeek = {},
                    onToggleShuffle = {},
                    onToggleRepeat = {},
                    onToggleArtworkStyle = {},
                    onFavoriteToggle = {},
                    onOpenQueue = {},
                    onOpenSleepTimer = {},
                    onOpenSongInfo = {},
                    onClose = {}
                )
            }
        }
        rule.waitForIdle()

        val rootBounds = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val volBounds = rule.onNodeWithTag("music_volume_bar").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val cardArtBounds = rule.onNodeWithTag("music_player_artwork").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val hapticBounds = rule.onNodeWithTag("music_beat_haptics").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val vocalsTile = rule.onNodeWithContentDescription("Equalizer: ${MusicSoundMode.VOCAL_BOOST.displayName}")
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot

        // Right-side vertical capsule volume bar
        assertTrue("Volume bar must be vertical: $volBounds", volBounds.height > volBounds.width * 3f)
        assertTrue(
            "Volume bar must sit on the right edge: left=${volBounds.left}, rootRight=${rootBounds.right}",
            volBounds.left >= rootBounds.right * 0.72f
        )

        // Volume slider vertically aligns with and matches the square album artwork height
        val volCenterY = (volBounds.top + volBounds.bottom) / 2f
        val artCenterY = (cardArtBounds.top + cardArtBounds.bottom) / 2f
        assertTrue(
            "Volume bar center Y ($volCenterY) should align with artwork center Y ($artCenterY)",
            kotlin.math.abs(volCenterY - artCenterY) <= 6f
        )
        assertTrue(
            "Volume bar ($volBounds) must sit strictly within artwork vertical span ($cardArtBounds)",
            volBounds.top >= cardArtBounds.top - 4f && volBounds.bottom <= cardArtBounds.bottom + 4f
        )

        // Artwork centered symmetrically horizontally even when side volume capsule is visible
        val leftMargin = cardArtBounds.left - rootBounds.left
        val rightMargin = rootBounds.right - cardArtBounds.right
        assertTrue(
            "CARD artwork should be horizontally symmetric: left=$leftMargin, right=$rightMargin",
            kotlin.math.abs(leftMargin - rightMargin) <= 4f
        )

        // Bottom Vibrate tile right beside Vocals, song title gets extra room without upper haptic button
        assertTrue("Vibrate tile sits right of Vocals", hapticBounds.left >= vocalsTile.right - 2f)
        rule.onNodeWithText("Vibrate").assertIsDisplayed()
        val favBounds = rule.onNodeWithContentDescription("Favorite").fetchSemanticsNode().boundsInRoot
        assertTrue("Vibrate moved below Favorite row", hapticBounds.top >= favBounds.bottom)

        // Switch to VINYL and verify horizontal symmetry holds too
        rule.runOnIdle { style = "VINYL" }
        rule.waitForIdle()
        val vinylArtBounds = rule.onNodeWithTag("music_player_artwork").fetchSemanticsNode().boundsInRoot
        val vLeft = vinylArtBounds.left - rootBounds.left
        val vRight = rootBounds.right - vinylArtBounds.right
        assertTrue(
            "VINYL artwork should be horizontally symmetric: left=$vLeft, right=$vRight",
            kotlin.math.abs(vLeft - vRight) <= 4f
        )

        // No brightness control in music player (left-edge drag must not show brightness UI)
        rule.onRoot().performTouchInput {
            swipe(
                start = Offset(right * 0.10f, bottom * 0.65f),
                end = Offset(right * 0.10f, bottom * 0.30f),
                durationMillis = 150
            )
        }
        rule.waitForIdle()
        assertEquals(0, rule.onAllNodesWithText("Brightness", substring = true).fetchSemanticsNodes().size)

        // Right-edge vertical gesture swipe changes volume and keeps the slider active
        val volInitial = rule.onNodeWithTag("music_volume_bar").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.StateDescription]
        rule.onRoot().performTouchInput {
            swipe(
                start = Offset(right * 0.90f, bottom * 0.30f),
                end = Offset(right * 0.90f, bottom * 0.75f),
                durationMillis = 160
            )
        }
        rule.waitForIdle()
        val volAfterDown = rule.onNodeWithTag("music_volume_bar").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.StateDescription]
        rule.onRoot().performTouchInput {
            swipe(
                start = Offset(right * 0.90f, bottom * 0.75f),
                end = Offset(right * 0.90f, bottom * 0.25f),
                durationMillis = 160
            )
        }
        rule.waitForIdle()
        val volAfterUp = rule.onNodeWithTag("music_volume_bar").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.StateDescription]
        assertTrue(
            "Right-edge vertical swipe must adjust volume (initial=$volInitial, down=$volAfterDown, up=$volAfterUp)",
            volAfterDown != volInitial || volAfterUp != volAfterDown
        )

        // Volume slider remains visible at 2.5s and auto-hides after 5 seconds idle
        rule.mainClock.advanceTimeBy(2500L)
        rule.waitForIdle()
        rule.onNodeWithTag("music_volume_bar").assertIsDisplayed()

        rule.mainClock.advanceTimeBy(3000L)
        rule.waitForIdle()
        assertEquals(
            "Volume bar should auto-hide after 5s idle",
            0,
            rule.onAllNodesWithTag("music_volume_bar").fetchSemanticsNodes().size
        )

        // Swiping vertically on right edge wakes and shows the volume bar for another 5s
        rule.onRoot().performTouchInput {
            swipe(
                start = Offset(right * 0.90f, bottom * 0.65f),
                end = Offset(right * 0.90f, bottom * 0.30f),
                durationMillis = 160
            )
        }
        rule.waitForIdle()
        rule.onNodeWithTag("music_volume_bar").assertIsDisplayed()
    }

    @Test
    fun musicSongDividerIsWideAndBalanced() {
        val song = MusicItem(
            id = 92L,
            uri = Uri.EMPTY,
            title = "Divider Width Track",
            artist = "Artist",
            album = "Album",
            albumId = -2L,
            duration = 180_000L,
            size = 2048L
        )
        rule.setContent {
            AppRoot {
                Box(Modifier.fillMaxWidth()) {
                    MusicListItem(
                        song = song,
                        isCurrentlyPlaying = false,
                        isPlaying = false,
                        isFavorite = false,
                        showDivider = true,
                        onFavoriteToggle = {},
                        onClick = {}
                    )
                }
            }
        }
        rule.waitForIdle()
        val rootBounds = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val dividerBounds = rule.onNodeWithTag("music_song_divider").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val ratio = dividerBounds.width / rootBounds.width.coerceAtLeast(1f)
        assertTrue("Song divider should span at least 78% of row width, was $ratio", ratio >= 0.78f)
    }

    @Test
    fun homeSwitchNavPillSlidesSmoothlyBetweenTabsOnNarrowWidth() {
        var activeTab by mutableStateOf("Video")
        var isSliding by mutableStateOf(false)
        var dragProgress by mutableStateOf(1f)
        val slideProgressSamples = mutableListOf<Float>()

        rule.setContent {
            AppRoot {
                val pagerState = androidx.compose.foundation.pager.rememberPagerState(initialPage = 1) { 3 }
                LaunchedEffect(isSliding) {
                    if (!isSliding) return@LaunchedEffect
                    androidx.compose.runtime.snapshotFlow { dragProgress }
                        .collect { progress ->
                            val basePage = kotlin.math.round(progress).toInt().coerceIn(0, 2)
                            val offsetFraction = (progress - basePage).coerceIn(-0.5f, 0.5f)
                            pagerState.scrollToPage(basePage, offsetFraction)
                        }
                }
                LaunchedEffect(activeTab, isSliding) {
                    if (isSliding) return@LaunchedEffect
                    val target = when (activeTab) {
                        "MYCinema" -> 0
                        "Music" -> 2
                        else -> 1
                    }
                    if (pagerState.currentPage != target) {
                        pagerState.animateScrollToPage(target)
                    }
                }
                Box(
                    modifier = Modifier.width(360.dp).fillMaxSize(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    androidx.compose.foundation.pager.HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        Text("Page_$page")
                    }
                    HomeSwitchNavPill(
                        currentTab = activeTab,
                        pagerState = pagerState,
                        isCompactNarrow = true,
                        onPillSlideChanged = { sliding, progress ->
                            isSliding = sliding
                            dragProgress = progress
                            if (sliding) slideProgressSamples += progress
                        },
                        onSelectTab = { activeTab = it }
                    )
                }
            }
        }
        rule.waitForIdle()

        fun indicatorX() = rule.onNodeWithTag("home_nav_indicator")
            .fetchSemanticsNode().boundsInRoot.left
        val videoX = indicatorX()
        rule.onNodeWithContentDescription("Music").performClick()
        rule.waitForIdle()
        assertTrue(indicatorX() > videoX)
        rule.onNodeWithContentDescription("MYCinema").performClick()
        rule.waitForIdle()
        assertTrue(indicatorX() < videoX)
        rule.onNodeWithContentDescription("Video").performClick()
        rule.waitForIdle()
        assertEquals(videoX, indicatorX(), 1f)

        // Slide right from Video -> Music cleanly on narrow 360dp width
        rule.onNodeWithTag("home_nav_pill").performTouchInput {
            swipe(
                start = Offset(width * 0.50f, height * 0.5f),
                end = Offset(width * 0.90f, height * 0.5f),
                durationMillis = 160
            )
        }
        rule.waitForIdle()
        assertEquals("Music", activeTab)
        assertTrue("Continuous pill slide should emit intermediate progress samples", slideProgressSamples.size >= 2)

        // Slide rapidly back left from Music -> MYCinema
        rule.onNodeWithTag("home_nav_pill").performTouchInput {
            swipe(
                start = Offset(width * 0.85f, height * 0.5f),
                end = Offset(width * 0.12f, height * 0.5f),
                durationMillis = 120
            )
        }
        rule.waitForIdle()
        assertEquals("MYCinema", activeTab)
    }

    @Test
    fun settingsSplitsBasicAndAdvanceTabsAndTogglesAppLandscapeMode() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = com.example.ymediaplayer.data.AppPreferences(context)
        val priorLandscape = prefs.isAppLandscapeOrientationEnabled()
        prefs.setAppLandscapeOrientationEnabled(false)

        try {
            rule.setContent {
                AppRoot {
                    SettingsScreen(onBack = {})
                }
            }
            rule.waitForIdle()

            // Only two simple category tabs exist: Basic Settings and Advance Settings
            rule.onNodeWithTag("settings_tab_basic").assertIsDisplayed()
            rule.onNodeWithTag("settings_tab_advance").assertIsDisplayed()

            // Basic Settings shows Display & Orientation with App Landscape Mode toggle (default OFF)
            rule.onNodeWithText("Display & Orientation").assertIsDisplayed()
            rule.onNodeWithTag("settings_app_landscape_toggle").assertIsDisplayed().performClick()
            rule.waitForIdle()
            assertTrue("Toggling App Landscape Mode must persist true", prefs.isAppLandscapeOrientationEnabled())

            // Switching to Advance Settings shows Advance sections
            rule.onNodeWithTag("settings_tab_advance").performClick()
            rule.waitForIdle()
            rule.onNodeWithText("Video Engine & Pro Playback").assertIsDisplayed()
        } finally {
            prefs.setAppLandscapeOrientationEnabled(priorLandscape)
        }
    }

    @Test
    fun musicSeekBarTapImmediatelyAfterStartSeeksWithoutResettingToZero() {
        val song = MusicItem(
            id = 404L,
            uri = Uri.parse("content://media/external/audio/media/404"),
            title = "Instant Seek Song",
            artist = "Artist",
            album = "Album",
            albumId = 40L,
            duration = 200_000L,
            size = 2048L
        )
        var reportedPos by androidx.compose.runtime.mutableLongStateOf(0L)
        var liveDuration by androidx.compose.runtime.mutableLongStateOf(200_000L)
        var seekTargetRecorded = -1L

        rule.setContent {
            AppRoot {
                FullScreenMusicPlayer(
                    song = song,
                    isPlaying = true,
                    currentPosition = reportedPos,
                    duration = liveDuration,
                    isShuffle = false,
                    repeatMode = Player.REPEAT_MODE_OFF,
                    artworkStyle = "CARD",
                    sleepTimerSecondsRemaining = 0,
                    isFavorite = false,
                    onPlayPause = {},
                    onNext = {},
                    onPrev = {},
                    onSeek = { target ->
                        seekTargetRecorded = target
                    },
                    onToggleShuffle = {},
                    onToggleRepeat = {},
                    onToggleArtworkStyle = {},
                    onFavoriteToggle = {},
                    onOpenQueue = {},
                    onOpenSleepTimer = {},
                    onOpenSongInfo = {},
                    onClose = {}
                )
            }
        }
        rule.waitForIdle()

        // Tap near 60% on the progress bar right after start while reportedPos is still 0ms
        rule.onNodeWithTag("music_seek_bar").assertIsDisplayed().performTouchInput {
            click(Offset(width * 0.60f, centerY))
        }
        rule.waitForIdle()
        assertTrue("Tap on seek bar should seek past 80s (got $seekTargetRecorded)", seekTargetRecorded >= 80_000L)

        // Simulate duration update & initial stale 0ms poll frame; display must NOT jump back to 00:00
        rule.runOnIdle {
            liveDuration = 200_500L
            reportedPos = 150L
        }
        rule.waitForIdle()
        val stateDesc = rule.onNodeWithTag("music_seek_bar").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.StateDescription]
        assertTrue(
            "Seekbar display should stay near tapped target rather than snapping to 00:00 ($stateDesc)",
            !stateDesc.startsWith("00:00")
        )
    }
}
