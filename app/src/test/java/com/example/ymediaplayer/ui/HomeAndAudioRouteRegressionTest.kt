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
    }
}
