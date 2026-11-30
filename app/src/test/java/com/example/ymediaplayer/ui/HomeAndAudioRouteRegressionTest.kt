package com.example.ymediaplayer.ui

import androidx.compose.ui.graphics.Color
import androidx.media3.common.Player
import com.example.ymediaplayer.data.VideoFolder
import com.example.ymediaplayer.data.VideoItem
import com.example.ymediaplayer.player.AudioRouteRecoveryPolicy
import com.example.ymediaplayer.player.AudioRouteTransition
import android.net.Uri
import org.mockito.Mockito.mock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeAndAudioRouteRegressionTest {

    @Test
    fun bottomSwitchBackdropTintIsAlwaysNeutralGrayscale() {
        val tints = listOf(
            neutralHomeBackdropTint(isDark = true, baseBackground = Color.Black),
            neutralHomeBackdropTint(isDark = true, baseBackground = Color(0xFF14161D)),
            neutralHomeBackdropTint(isDark = false, baseBackground = Color(0xFFF8FAFC))
        )
        tints.forEach { tint ->
            val maxDiff = maxOf(
                kotlin.math.abs(tint.red - tint.green),
                kotlin.math.abs(tint.green - tint.blue),
                kotlin.math.abs(tint.red - tint.blue)
            )
            assertTrue("Backdrop tint $tint must have zero chromatic theme cast", maxDiff < 0.002f)
        }
    }

    @Test
    fun audioRoutePolicyDetectsBluetoothSwapAndStuckPlaybackRecovery() {
        assertEquals(
            AudioRouteTransition.NONE,
            AudioRouteRecoveryPolicy.detectExternalDeviceChange(setOf(11), setOf(11))
        )
        assertEquals(
            AudioRouteTransition.DISCONNECTED_ALL,
            AudioRouteRecoveryPolicy.detectExternalDeviceChange(setOf(11), emptySet())
        )
        assertEquals(
            AudioRouteTransition.CONNECTED_OR_SWITCHED,
            AudioRouteRecoveryPolicy.detectExternalDeviceChange(setOf(11), setOf(22))
        )
        assertEquals(
            AudioRouteTransition.CONNECTED_OR_SWITCHED,
            AudioRouteRecoveryPolicy.detectExternalDeviceChange(emptySet(), setOf(22))
        )

        assertTrue(
            AudioRouteRecoveryPolicy.shouldRebuildStuckPlayback(
                isPlaying = false,
                playWhenReady = false,
                playbackState = Player.STATE_READY,
                playbackSuppressionReason = Player.PLAYBACK_SUPPRESSION_REASON_NONE,
                hasPlayerError = false,
                hasLoadedMedia = true,
                routeNeedsRebind = true
            )
        )
        assertTrue(
            AudioRouteRecoveryPolicy.shouldRebuildStuckPlayback(
                isPlaying = false,
                playWhenReady = true,
                playbackState = Player.STATE_READY,
                playbackSuppressionReason = Player.PLAYBACK_SUPPRESSION_REASON_NONE,
                hasPlayerError = false,
                hasLoadedMedia = true,
                routeNeedsRebind = false
            )
        )
        assertTrue(
            AudioRouteRecoveryPolicy.shouldRebuildStuckPlayback(
                isPlaying = false,
                playWhenReady = false,
                playbackState = Player.STATE_IDLE,
                playbackSuppressionReason = Player.PLAYBACK_SUPPRESSION_REASON_NONE,
                hasPlayerError = false,
                hasLoadedMedia = true,
                routeNeedsRebind = false
            )
        )
        assertFalse(
            AudioRouteRecoveryPolicy.shouldRebuildStuckPlayback(
                isPlaying = false,
                playWhenReady = false,
                playbackState = Player.STATE_READY,
                playbackSuppressionReason = Player.PLAYBACK_SUPPRESSION_REASON_NONE,
                hasPlayerError = false,
                hasLoadedMedia = true,
                routeNeedsRebind = false
            )
        )
    }

    @Test
    fun videoScrollKeysKeepTopAnchorFirstAndRestoreFolderKeyAcrossShelfChanges() {
        val sampleVideo = VideoItem(
            id = 1L,
            uri = mock(Uri::class.java),
            title = "Clip",
            duration = 10_000L,
            size = 1024L,
            bucketId = "b1",
            bucketName = "Camera",
            relativePath = "DCIM/Camera",
            dateAdded = 100L
        )
        val folders = (1..10).map { i ->
            VideoFolder(id = "b$i", name = "Folder $i", videos = listOf(sampleVideo.copy(id = i.toLong())))
        }

        val initialKeys = resolveVideoListItemKeys(
            displayFolders = folders,
            hasRecentlyAdded = true,
            hasContinueWatching = false,
            isGridView = false
        )
        assertEquals("video_top_anchor", initialKeys.first())

        val expandedKeys = resolveVideoListItemKeys(
            displayFolders = folders,
            hasRecentlyAdded = true,
            hasContinueWatching = true,
            isGridView = false
        )
        // Cold start at index 0 stays at 0 even when Continue Watching is added
        assertEquals(0 to 0, resolveRestoredScrollTarget("video_top_anchor", 0, 0, expandedKeys))

        // Scrolled folder "folder_b7" moves down by 1 when Continue Watching appears and restores to exact new index
        val savedOldIndex = initialKeys.indexOf("folder_b7")
        val (restoredIdx, restoredOffset) = resolveRestoredScrollTarget(
            savedKey = "folder_b7",
            savedIndex = savedOldIndex,
            savedOffset = 48,
            currentKeys = expandedKeys
        )
        assertEquals(expandedKeys.indexOf("folder_b7"), restoredIdx)
        assertEquals(48, restoredOffset)
    }

    @Test
    fun resolveVideoListItemKeysSupportsAdaptiveMultiColumnGridAndList() {
        val sampleVideo = mock(VideoItem::class.java)
        val folders = (1..7).map { i ->
            VideoFolder(id = "f$i", name = "Folder $i", videos = listOf(sampleVideo))
        }
        val tabletGridKeys = resolveVideoListItemKeys(
            displayFolders = folders,
            hasRecentlyAdded = true,
            hasContinueWatching = true,
            isGridView = true,
            gridColumns = 3,
            listColumns = 2
        )
        assertEquals(listOf("chunk_f1", "chunk_f4", "chunk_f7"), tabletGridKeys.filter { it.startsWith("chunk_") })

        val tabletListKeys = resolveVideoListItemKeys(
            displayFolders = folders,
            hasRecentlyAdded = false,
            hasContinueWatching = false,
            isGridView = false,
            gridColumns = 3,
            listColumns = 2
        )
        assertEquals(
            listOf("folder_row_f1", "folder_row_f3", "folder_row_f5", "folder_row_f7"),
            tabletListKeys.filter { it.startsWith("folder_row_") }
        )
    }

    @Test
    fun computeAdaptiveLayoutMetricsCoversPhoneFoldableAndTabletBreakpoints() {
        // Samsung Galaxy S24 portrait (~360dp width)
        val s24 = computeAdaptiveLayoutMetrics(screenWidthDp = 360, screenHeightDp = 780, smallestScreenWidthDp = 360)
        assertEquals(AppWidthClass.COMPACT_NARROW, s24.widthClass)
        assertTrue(s24.isCompactNarrow)
        assertFalse(s24.isTablet)
        assertEquals(1, s24.folderListColumns)
        assertEquals(2, s24.folderGridColumns)
        assertEquals(2, s24.albumGridColumns)

        // Standard phone (412dp)
        val phone = computeAdaptiveLayoutMetrics(screenWidthDp = 412, screenHeightDp = 915, smallestScreenWidthDp = 412)
        assertEquals(AppWidthClass.COMPACT, phone.widthClass)
        assertFalse(phone.isCompactNarrow)
        assertEquals(2, phone.videoGrid2Columns)
        assertEquals(3, phone.videoGrid3Columns)

        // Medium tablet / unfolded / phone landscape (680x380)
        val medium = computeAdaptiveLayoutMetrics(screenWidthDp = 680, screenHeightDp = 380, smallestScreenWidthDp = 600)
        assertEquals(AppWidthClass.MEDIUM, medium.widthClass)
        assertTrue(medium.isTablet)
        assertTrue(medium.isLandscape)
        assertTrue(medium.isShortHeight)
        assertEquals(2, medium.folderListColumns)
        assertEquals(3, medium.folderGridColumns)
        assertEquals(3, medium.albumGridColumns)

        // Expanded tablet (1024dp)
        val tablet = computeAdaptiveLayoutMetrics(screenWidthDp = 1024, screenHeightDp = 768, smallestScreenWidthDp = 768)
        assertEquals(AppWidthClass.EXPANDED, tablet.widthClass)
        assertTrue(tablet.isExpandedTablet)
        assertEquals(4, tablet.folderGridColumns)
        assertEquals(4, tablet.videoGrid2Columns)
        assertEquals(5, tablet.videoGrid3Columns)
        assertEquals(4, tablet.albumGridColumns)
    }

    @Test
    fun postUpdateOnlineMusicBannerShowsForUpgradesAndSuppressesAfterSeen() {
        // Upgraded from tracked older version -> show banner
        assertTrue(
            com.example.ymediaplayer.shouldShowOnlineMusicPostUpdateBanner(
                lastSeenVersionCode = 43,
                currentVersionCode = 44,
                firstInstallTimeMs = 1000L,
                lastUpdateTimeMs = 1000L,
                hasExistingUserPrefs = false
            )
        )
        // Upgraded from v2.8.3 (which didn't save lastSeenVersionCode) -> show banner
        assertTrue(
            com.example.ymediaplayer.shouldShowOnlineMusicPostUpdateBanner(
                lastSeenVersionCode = 0,
                currentVersionCode = 44,
                firstInstallTimeMs = 1000L,
                lastUpdateTimeMs = 20_000L,
                hasExistingUserPrefs = false
            )
        )
        assertTrue(
            com.example.ymediaplayer.shouldShowOnlineMusicPostUpdateBanner(
                lastSeenVersionCode = 0,
                currentVersionCode = 44,
                firstInstallTimeMs = 1000L,
                lastUpdateTimeMs = 1000L,
                hasExistingUserPrefs = true
            )
        )
        // Already seen v2.8.4 -> suppress banner
        assertFalse(
            com.example.ymediaplayer.shouldShowOnlineMusicPostUpdateBanner(
                lastSeenVersionCode = 44,
                currentVersionCode = 44,
                firstInstallTimeMs = 1000L,
                lastUpdateTimeMs = 20_000L,
                hasExistingUserPrefs = true
            )
        )
        // Pure fresh install with zero prior prefs -> suppress upgrade notice
        assertFalse(
            com.example.ymediaplayer.shouldShowOnlineMusicPostUpdateBanner(
                lastSeenVersionCode = 0,
                currentVersionCode = 44,
                firstInstallTimeMs = 1000L,
                lastUpdateTimeMs = 1000L,
                hasExistingUserPrefs = false
            )
        )
        assertTrue(com.example.ymediaplayer.update.UpdateManager.isNewer("3.0", "2.8.3"))
        assertTrue(com.example.ymediaplayer.update.UpdateManager.isNewer("3.1", "3.0"))
    }

    @Test
    fun resolveAppScreenOrientationDefaultsPortraitAndHonorsLandscapeSetting() {
        assertEquals(
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            VideoOrientationPolicy.resolveAppScreenOrientation(allowLandscape = false)
        )
        assertEquals(
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR,
            VideoOrientationPolicy.resolveAppScreenOrientation(allowLandscape = true)
        )
    }

    @Test
    fun topBarControlStyleInvertsColorsWhenActiveAcrossAllPlayerThemes() {
        val blackInk = Color(0xFF0A0B10)
        val inactiveDarkBg = Color(0xFF161722)

        PlayerTheme.entries.forEach { theme ->
            val isWhite = theme == PlayerTheme.WHITE
            val activeStyle = resolveTopBarControlStyle(
                isActive = true,
                isWhiteTheme = isWhite,
                accentColor = theme.primaryAccent,
                darkTextPrimary = blackInk
            )
            val inactiveStyle = resolveTopBarControlStyle(
                isActive = false,
                isWhiteTheme = isWhite,
                accentColor = theme.primaryAccent,
                darkTextPrimary = blackInk
            )

            assertEquals("Active button contentTint must swap to black for ${theme.name}", blackInk, activeStyle.contentTint)
            if (isWhite) {
                assertEquals("Active white-theme fill must be solid white", Color(0xFFFFFFFF), activeStyle.backgroundColor)
                assertEquals("Inactive white-theme icon must be white", Color.White, inactiveStyle.contentTint)
            } else {
                assertEquals("Active ${theme.name} fill must swap to accent color", theme.primaryAccent, activeStyle.backgroundColor)
                assertEquals("Inactive ${theme.name} fill must remain dark/black", inactiveDarkBg, inactiveStyle.backgroundColor)
                assertEquals("Inactive ${theme.name} icon must match accent", theme.primaryAccent, inactiveStyle.contentTint)
            }
        }
    }

    @Test
    fun saturateForLightCanvasPreservesVibrantChromaOnWhiteTheme() {
        val coloredThemes = PlayerTheme.entries.filter { it != PlayerTheme.WHITE }
        coloredThemes.forEach { theme ->
            val boostedPrimary = theme.primaryAccent.saturateForLightCanvas(2.32f)
            val maxChannel = maxOf(boostedPrimary.red, boostedPrimary.green, boostedPrimary.blue)
            val minChannel = minOf(boostedPrimary.red, boostedPrimary.green, boostedPrimary.blue)
            val hsvSat = if (maxChannel > 0f) (maxChannel - minChannel) / maxChannel else 0f
            assertTrue(
                "Light canvas pigment for ${theme.name} must remain saturated (was $hsvSat)",
                hsvSat >= 0.82f
            )
            assertTrue("Alpha must remain preserved", kotlin.math.abs(boostedPrimary.alpha - theme.primaryAccent.alpha) < 0.01f)
        }
        // Achromatic pure white/gray remains neutral
        assertEquals(Color.White, Color.White.saturateForLightCanvas(2.32f))
    }
}
