@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.example.ymediaplayer.ui

import android.content.Intent
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ymediaplayer.data.AppPreferences
import com.example.ymediaplayer.data.VideoItem
import com.example.ymediaplayer.player.VideoPlaybackManager
import org.junit.*
import org.junit.Assert.*
import java.io.File

class VideoInteractionRegressionTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val context = ins.targetContext
    private lateinit var scenario: ActivityScenario<VideoPlayerActivity>
    private lateinit var file: File
    private var oldQueue: List<VideoItem>? = null
    private lateinit var savedPreferences: Map<String, *>
    private fun main(action: () -> Unit) = ins.runOnMainSync(action)
    private fun waitFor(condition: () -> Boolean) {
        val end = android.os.SystemClock.elapsedRealtime() + 15000
        while (android.os.SystemClock.elapsedRealtime() < end) {
            var ready = false
            main { ready = condition() }
            if (ready) return
            Thread.sleep(70)
        }
        error("Timed out awaiting video playback")
    }
    @Before fun setup() {
        check(context.packageName.endsWith(".debug") ||
            InstrumentationRegistry.getArguments().getString("allowReleaseQa") == "true")
        for (command in listOf("input keyevent KEYCODE_WAKEUP", "wm dismiss-keyguard")) {
            android.os.ParcelFileDescriptor.AutoCloseInputStream(ins.uiAutomation.executeShellCommand(command))
                .use { it.readBytes() }
        }
        savedPreferences = context.getSharedPreferences("ymedia_prefs", Context.MODE_PRIVATE).all.toMap()
        file = File(context.filesDir, "QA_Hidden_Video.mp4")
        ins.context.assets.open("QA_Hidden_30s.mp4").use { input -> file.outputStream().use { input.copyTo(it) } }
        val uri = Uri.fromFile(file)
        main {
            VideoPlaybackManager.releasePlayer()
            oldQueue = VideoPlaybackManager.activePlaylistQueue
            VideoPlaybackManager.activePlaylistQueue = listOf(VideoItem(999001, uri, file.name, 30000, file.length(), "qa", "qa"))
            AppPreferences(context).saveVideoProgress(uri.toString(), 0, 30000)
            AppPreferences(context).setVideoHapticsEnabled(false)
        }
        scenario = ActivityScenario.launch(Intent(context, VideoPlayerActivity::class.java)
            .putExtra(VideoPlayerActivity.EXTRA_VIDEO_URL, uri.toString()))
        waitFor { VideoPlaybackManager.player?.isPlaying == true && VideoPlaybackManager.player!!.duration > 0 }
    }
    @After fun cleanup() {
        if (::scenario.isInitialized) scenario.close()
        main {
            VideoPlaybackManager.releasePlayer()
            VideoPlaybackManager.activePlaylistQueue = oldQueue
        }
        if (::file.isInitialized) file.delete()
        if (::savedPreferences.isInitialized) {
            val editor = context.getSharedPreferences("ymedia_prefs", Context.MODE_PRIVATE).edit().clear()
            savedPreferences.forEach { (key, value) ->
                when (value) {
                    is String -> editor.putString(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                    is Boolean -> editor.putBoolean(key, value)
                    is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
                }
            }
            editor.commit()
            AppPreferences.clearCache()
        }
    }
    @Test fun backKeepsPlayerAttachedUntilExitAndSavesResumePosition() {
        val uri = Uri.fromFile(file).toString()
        val playerAttachedOnPause = java.util.concurrent.atomic.AtomicBoolean()
        main { VideoPlaybackManager.player!!.seekTo(5000L) }
        waitFor { (VideoPlaybackManager.player?.currentPosition ?: 0L) >= 5000L }
        scenario.onActivity { activity ->
            val player = VideoPlaybackManager.player
            activity.lifecycle.addObserver(androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE && activity.isFinishing) {
                    playerAttachedOnPause.set(player != null && VideoPlaybackManager.player === player)
                }
            })
        }

        rule.onNodeWithContentDescription("Back").performClick()
        waitFor { VideoPlaybackManager.player == null }

        assertTrue(playerAttachedOnPause.get())
        assertTrue(AppPreferences(context).getVideoProgress(uri) >= 5000L)
    }

    @Test fun hapticsTogglePersistsAndPlaybackSurvivesSeekAndPause() {
        main { VideoPlaybackManager.player!!.pause() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Haptics").assertExists()
        val hapticBounds = rule.onNodeWithContentDescription("Haptics").fetchSemanticsNode().boundsInRoot
        val enhanceBounds = rule.onNodeWithContentDescription("Enhanced mode").fetchSemanticsNode().boundsInRoot
        assertTrue("Haptics should precede Enhanced mode", hapticBounds.right <= enhanceBounds.left)
        main {
            AppPreferences(context).setVideoHapticsEnabled(false)
            VideoPlaybackManager.setHapticsEnabled(false)
        }
        if (VideoPlaybackManager.hasHapticSupport()) {
            rule.onNodeWithContentDescription("Haptics").performClick()
            rule.waitForIdle()
            main { assertTrue(AppPreferences(context).isVideoHapticsEnabled()) }
            main {
                VideoPlaybackManager.player!!.seekTo(5000)
                VideoPlaybackManager.player!!.pause()
            }
            rule.onNodeWithContentDescription("Haptics").performClick()
            rule.waitForIdle()
            main {
                assertFalse(AppPreferences(context).isVideoHapticsEnabled())
                assertFalse(VideoPlaybackManager.player!!.playWhenReady)
            }
        }
    }

    @Test fun pausedSeekMustRemainPaused() {
        main { VideoPlaybackManager.player!!.pause() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Play/Pause").assertExists()
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).performTouchInput {
            click(androidx.compose.ui.geometry.Offset(width * 0.5f, center.y))
        }
        Thread.sleep(350)
        main {
            val p = VideoPlaybackManager.player!!
            Log.i("HiddenAudit", "paused video seek position=${p.currentPosition} playWhenReady=${p.playWhenReady}")
            assertTrue("Seek must change position", p.currentPosition > 10000)
            assertFalse("Scrubbing paused video must preserve pause", p.playWhenReady)
        }
    }

    @Test fun hapticTuningLongPressSavesStrengthAndRouteTiming() {
        main { VideoPlaybackManager.player!!.pause() }
        rule.onNodeWithContentDescription("Haptics").performTouchInput { longClick() }
        rule.onNodeWithText("Haptic tuning").assertIsDisplayed()
        rule.onNode(SemanticsMatcher("Haptic strength slider") {
            it.config.contains(SemanticsProperties.ProgressBarRangeInfo) &&
                it.config[SemanticsProperties.ProgressBarRangeInfo].range == 0.25f..1.5f
        }).performSemanticsAction(SemanticsActions.SetProgress) { it(1.2f) }
        rule.onNode(SemanticsMatcher("Haptic sync slider") {
            it.config.contains(SemanticsProperties.ProgressBarRangeInfo) &&
                it.config[SemanticsProperties.ProgressBarRangeInfo].range == -250f..250f
        }).performSemanticsAction(SemanticsActions.SetProgress) { it(75f) }
        rule.onNodeWithText("Done").performClick()
        main {
            val manager = context.getSystemService(android.media.AudioManager::class.java)
            val route = com.example.ymediaplayer.player.currentHapticRoute(manager)
            assertEquals(1.2f, AppPreferences(context).getVideoHapticStrength(route), 0.01f)
            assertEquals(75L, AppPreferences(context).getVideoHapticSyncMs(route))
        }
        rule.onNodeWithContentDescription("Haptics").performTouchInput { longClick() }
        rule.onNodeWithText("Strength: 120%").assertExists()
        rule.onNodeWithText("Sync: +75 ms").assertExists()
        ins.uiAutomation.takeScreenshot()?.let { bitmap ->
            File(context.getExternalFilesDir(null), "haptics-tuning.png").outputStream().use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            bitmap.recycle()
        }
        rule.onNodeWithText("Reset").performClick()
        rule.onNodeWithText("Done").performClick()
        main {
            val route = com.example.ymediaplayer.player.currentHapticRoute(context.getSystemService(android.media.AudioManager::class.java))
            assertEquals(1f, AppPreferences(context).getVideoHapticStrength(route), 0f)
            assertEquals(0L, AppPreferences(context).getVideoHapticSyncMs(route))
        }
    }
    @Test fun videoSleepTimerMustSurviveActivityRecreation() {
        main { VideoPlaybackManager.player!!.pause() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("More").performSemanticsAction(SemanticsActions.OnClick) { it() }
        Thread.sleep(500)
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Sleep Timer").performSemanticsAction(SemanticsActions.OnClick) { it() }
        rule.onNodeWithText("15 Minutes").performSemanticsAction(SemanticsActions.OnClick) { it() }
        rule.onNodeWithContentDescription("More").performSemanticsAction(SemanticsActions.OnClick) { it() }
        rule.onNodeWithText("15m").assertExists()
        main { assertTrue(VideoPlaybackManager.sleepTimerSecondsRemaining.intValue > 850) }
        scenario.recreate()
        waitFor { VideoPlaybackManager.player != null }
        main {
            VideoPlaybackManager.player!!.pause()
            Log.i("VideoRegression", "Timer after recreate=${VideoPlaybackManager.sleepTimerSecondsRemaining.intValue}")
            assertTrue("Recreation must retain the running deadline", VideoPlaybackManager.sleepTimerSecondsRemaining.intValue > 0)
        }
        rule.waitForIdle()
        // Let the recreated window attach before sending a physical button tap.
        rule.mainClock.advanceTimeBy(250)
        if (rule.onAllNodesWithText("15m").fetchSemanticsNodes().isEmpty()) {
            rule.onNodeWithContentDescription("More").performClick()
        }
        ins.uiAutomation.takeScreenshot()?.let { bitmap ->
            File(context.getExternalFilesDir(null), "video-timer-after-fixed.png").outputStream().use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        rule.waitUntil(5_000) { rule.onAllNodesWithText("15m").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("15m").assertExists("Configured video sleep timer must survive Activity recreation")
    }
    @Test fun threeFingerGestureThenReleaseDoesNotFreezeControls() {
        exerciseSystemGesture(cancelGesture = false)
    }
    @Test fun threeFingerGestureCancellationDoesNotFreezeControls() {
        exerciseSystemGesture(cancelGesture = true)
    }
    private fun exerciseSystemGesture(cancelGesture: Boolean) {
        main { VideoPlaybackManager.player!!.pause() }
        rule.waitForIdle()
        rule.onRoot().performTouchInput {
            down(0, androidx.compose.ui.geometry.Offset(width * 0.30f, height * 0.42f))
            down(1, androidx.compose.ui.geometry.Offset(width * 0.50f, height * 0.42f))
            down(2, androidx.compose.ui.geometry.Offset(width * 0.70f, height * 0.42f))
            moveBy(0, androidx.compose.ui.geometry.Offset(0f, 100f))
            moveBy(1, androidx.compose.ui.geometry.Offset(0f, 100f))
            moveBy(2, androidx.compose.ui.geometry.Offset(0f, 100f))
            if (cancelGesture) cancel() else { up(2); up(1); up(0) }
        }
        // A new tap must toggle controls after either UPs or ACTION_CANCEL.
        Thread.sleep(400)
        rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.5f, height * 0.38f)) }
        rule.onNodeWithContentDescription("Play/Pause").assertDoesNotExist()
        Thread.sleep(400)
        rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.5f, height * 0.38f)) }
        rule.onNodeWithContentDescription("Play/Pause").assertIsDisplayed().performClick()
        waitFor { VideoPlaybackManager.player?.isPlaying == true }
        // The 16-ms progress poll intentionally keeps short playing videos busy.
        // Verify real playback, then pause before asking Espresso to await idle.
        main { VideoPlaybackManager.player!!.pause() }
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Sleep Timer").assertExists()
    }
    @Test fun videoTimerExpiresAfterRecreationWithoutRestartingTheDeadline() {
        main { VideoPlaybackManager.startSleepTimer(3000L) }
        scenario.recreate()
        waitFor { VideoPlaybackManager.player != null }
        main { VideoPlaybackManager.player!!.play() }
        waitFor { VideoPlaybackManager.player!!.isPlaying }
        waitFor { VideoPlaybackManager.sleepTimerSecondsRemaining.intValue == 0 }
        main { assertFalse(VideoPlaybackManager.player!!.playWhenReady) }
    }

    @Test fun topBarHasBackgroundPlayHeadphonesAndPlaylistInsideMoreMenu() {
        main { VideoPlaybackManager.player!!.pause() }
        rule.waitForIdle()
        // Tap top bar Background Play headphone icon directly and verify it updates preference
        rule.onNodeWithTag("video_top_bg_play").assertIsDisplayed()
        val initialBg = AppPreferences(context).isBackgroundPlayEnabled()
        rule.onNodeWithTag("video_top_bg_play").performClick()
        rule.waitForIdle()
        assertEquals(!initialBg, AppPreferences(context).isBackgroundPlayEnabled())

        // Playlist option moved inside the 3-dots ("More") menu rather than top bar
        rule.onNodeWithTag("video_more_playlist").assertDoesNotExist()
        rule.onNodeWithContentDescription("More").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("video_more_playlist").performScrollTo().assertIsDisplayed().performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("Playlist", substring = true)
    }

    @Test fun topBarSeparatesTitleRowAboveOptionsAndHudZeroOverlap() {
        main { VideoPlaybackManager.player!!.pause() }
        rule.waitForIdle()

        val rootBounds = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val isLandscape = rootBounds.width > rootBounds.height
        val backBounds = rule.onNodeWithContentDescription("Back").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val titleBounds = rule.onNodeWithText("QA_Hidden_Video", substring = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val optionsBounds = rule.onNodeWithTag("video_top_options_row").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val subBounds = rule.onNodeWithContentDescription("Subtitles").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val favBounds = rule.onNodeWithTag("video_top_favorite").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val moreBounds = rule.onNodeWithContentDescription("More").assertIsDisplayed().fetchSemanticsNode().boundsInRoot

        if (isLandscape) {
            assertTrue(
                "Title ($titleBounds) must sit strictly right of Back ($backBounds) on Row 1",
                titleBounds.left >= backBounds.right - 1f
            )
            assertTrue(
                "Options row ($optionsBounds) must sit on Row 1 strictly right of Title ($titleBounds) with zero overlap",
                optionsBounds.left >= titleBounds.right - 1f
            )
        } else {
            assertTrue(
                "Options row ($optionsBounds) must sit strictly below Back/Title row (back=$backBounds, title=$titleBounds)",
                optionsBounds.top >= maxOf(backBounds.bottom, titleBounds.bottom) - 1f
            )
            assertTrue(
                "Favorite button ($favBounds) must sit below Back/Title row (back=$backBounds, title=$titleBounds)",
                favBounds.top >= maxOf(backBounds.bottom, titleBounds.bottom) - 1f
            )
        }
        assertTrue(
            "Favorite button ($favBounds) must sit strictly between Subtitles ($subBounds) and More ($moreBounds)",
            favBounds.left >= subBounds.right - 1f && moreBounds.left >= favBounds.right - 1f
        )

        // Verify initial brightness/auto button and volume sliders stay strictly between top options and bottom buttons
        val enhanceBounds = rule.onNodeWithContentDescription("Enhanced mode").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val autoBtnNodes = rule.onAllNodesWithTag("video_brightness_auto_button").fetchSemanticsNodes()
        val brightnessNodes = rule.onAllNodesWithTag("video_brightness_bar").fetchSemanticsNodes()
        val volumeNodes = rule.onAllNodesWithTag("video_volume_bar").fetchSemanticsNodes()
        val topRowBottom = maxOf(backBounds.bottom, titleBounds.bottom, optionsBounds.bottom)
        if (autoBtnNodes.isNotEmpty() && brightnessNodes.isNotEmpty()) {
            val autoBounds = autoBtnNodes.first().boundsInRoot
            val bBounds = brightnessNodes.first().boundsInRoot
            assertTrue("System brightness button ($autoBounds) must sit above brightness slider ($bBounds)", autoBounds.bottom <= bBounds.top + 1f)
            assertTrue("System brightness button ($autoBounds) must sit below top bar ($topRowBottom)", autoBounds.top >= topRowBottom - 1f)
            assertTrue("Brightness slider ($bBounds) must stay above bottom controls (${enhanceBounds.top})", bBounds.bottom <= enhanceBounds.top + 1f)
        }
        if (volumeNodes.isNotEmpty()) {
            val vBounds = volumeNodes.first().boundsInRoot
            assertTrue("Volume slider ($vBounds) must sit below top bar ($topRowBottom)", vBounds.top >= topRowBottom - 1f)
            assertTrue("Volume slider ($vBounds) must stay above bottom controls (${enhanceBounds.top})", vBounds.bottom <= enhanceBounds.top + 1f)
        }

        rule.onNodeWithTag("video_top_bg_play").assertIsDisplayed().performClick()
        rule.waitForIdle()
        val hudBounds = rule.onNodeWithTag("video_quick_hud").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Quick HUD ($hudBounds) must sit strictly below top bar ($topRowBottom)",
            hudBounds.top >= topRowBottom - 1f
        )
    }

    @Test fun landscapeTopBarEllipsisAndSlidersZeroOverlap() {
        main {
            VideoPlaybackManager.player!!.pause()
            scenario.onActivity { it.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        }
        rule.waitUntil(5_000) {
            val b = rule.onRoot().fetchSemanticsNode().boundsInRoot
            b.width > b.height
        }
        rule.waitForIdle()

        val backBounds = rule.onNodeWithContentDescription("Back").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val titleBounds = rule.onNodeWithText("QA_Hidden_Video", substring = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val optionsBounds = rule.onNodeWithTag("video_top_options_row").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val enhanceBounds = rule.onNodeWithContentDescription("Enhanced mode").assertIsDisplayed().fetchSemanticsNode().boundsInRoot

        assertTrue(
            "Landscape Title ($titleBounds) must sit strictly right of Back ($backBounds)",
            titleBounds.left >= backBounds.right - 1f
        )
        assertTrue(
            "Landscape Options ($optionsBounds) must stay on Row 1 strictly right of Title ($titleBounds)",
            optionsBounds.left >= titleBounds.right - 1f && optionsBounds.top < titleBounds.bottom + 24f
        )

        // Trigger both brightness (left) and volume (right) bars in landscape and verify size + zero overlap
        rule.onRoot().performTouchInput {
            swipe(
                start = androidx.compose.ui.geometry.Offset(width * 0.14f, height * 0.62f),
                end = androidx.compose.ui.geometry.Offset(width * 0.14f, height * 0.36f),
                durationMillis = 120
            )
        }
        Thread.sleep(150)
        val autoBounds = rule.onNodeWithTag("video_brightness_auto_button").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val bBounds = rule.onNodeWithTag("video_brightness_bar").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val topRowBottom = maxOf(backBounds.bottom, titleBounds.bottom, optionsBounds.bottom)
        assertTrue("Sys button ($autoBounds) must sit above brightness slider ($bBounds)", autoBounds.bottom <= bBounds.top + 1f)
        assertTrue("Sys button ($autoBounds) must stay below Row 1 ($topRowBottom)", autoBounds.top >= topRowBottom - 1f)
        assertTrue("Brightness slider ($bBounds) must stay above bottom controls (${enhanceBounds.top})", bBounds.bottom <= enhanceBounds.top + 1f)

        rule.onRoot().performTouchInput {
            swipe(
                start = androidx.compose.ui.geometry.Offset(width * 0.86f, height * 0.62f),
                end = androidx.compose.ui.geometry.Offset(width * 0.86f, height * 0.36f),
                durationMillis = 120
            )
        }
        Thread.sleep(150)
        val vBounds = rule.onNodeWithTag("video_volume_bar").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Landscape Volume slider ($vBounds) must stay below Row 1 ($topRowBottom)", vBounds.top >= topRowBottom - 1f)
        assertTrue("Landscape Volume slider ($vBounds) must stay above bottom controls (${enhanceBounds.top})", vBounds.bottom <= enhanceBounds.top + 1f)
    }

    @Test fun brightnessSystemToggleDefaultsOnAndPersistsUserChoice() {
        // Verify preference defaults to ON when unset
        main {
            context.getSharedPreferences("ymedia_prefs", Context.MODE_PRIVATE)
                .edit().remove("player_auto_brightness").commit()
            AppPreferences.clearCache()
            assertTrue(AppPreferences(context).isAutoBrightnessEnabled())
            VideoPlaybackManager.player!!.pause()
        }
        rule.waitForIdle()

        // Swipe left edge to reveal brightness bar + Sys button, then toggle Sys ON -> assert ON -> toggle OFF -> assert OFF
        rule.onRoot().performTouchInput {
            swipe(
                start = androidx.compose.ui.geometry.Offset(width * 0.14f, height * 0.62f),
                end = androidx.compose.ui.geometry.Offset(width * 0.14f, height * 0.42f),
                durationMillis = 120
            )
        }
        Thread.sleep(150)
        rule.onNodeWithTag("video_brightness_auto_button").assertIsDisplayed().performClick()
        rule.waitForIdle()
        assertTrue(AppPreferences(context).isAutoBrightnessEnabled())
        assertEquals(
            "Phone system brightness on",
            rule.onNodeWithTag("video_brightness_auto_button").fetchSemanticsNode()
                .config[SemanticsProperties.ContentDescription].firstOrNull()
        )

        rule.onNodeWithTag("video_brightness_auto_button").performClick()
        rule.waitForIdle()
        assertFalse(AppPreferences(context).isAutoBrightnessEnabled())
        assertEquals(
            "Phone system brightness off",
            rule.onNodeWithTag("video_brightness_auto_button").fetchSemanticsNode()
                .config[SemanticsProperties.ContentDescription].firstOrNull()
        )

        // Recreate Activity and verify user's OFF setup is remembered
        scenario.recreate()
        waitFor { VideoPlaybackManager.player != null }
        main { VideoPlaybackManager.player!!.pause() }
        rule.waitForIdle()

        assertFalse(AppPreferences(context).isAutoBrightnessEnabled())
        rule.onRoot().performTouchInput {
            swipe(
                start = androidx.compose.ui.geometry.Offset(width * 0.14f, height * 0.62f),
                end = androidx.compose.ui.geometry.Offset(width * 0.14f, height * 0.42f),
                durationMillis = 120
            )
        }
        Thread.sleep(150)
        rule.onNodeWithTag("video_brightness_auto_button").assertIsDisplayed()
        assertEquals(
            "Phone system brightness off",
            rule.onNodeWithTag("video_brightness_auto_button").fetchSemanticsNode()
                .config[SemanticsProperties.ContentDescription].firstOrNull()
        )
    }

    @Test fun brightnessAndVolumeSlidersAutoHideTwoSecondsAfterOpenAndTouchRelease() {
        main {
            AppPreferences(context).setBrightnessGestureEnabled(true)
            AppPreferences(context).setVolumeGestureEnabled(true)
            VideoPlaybackManager.player!!.pause()
        }
        rule.waitForIdle()

        // Allow initial 2-second open window to finish and confirm both sliders hide automatically
        Thread.sleep(2300)
        rule.waitForIdle()
        rule.onNodeWithTag("video_brightness_bar").assertDoesNotExist()
        rule.onNodeWithTag("video_volume_bar").assertDoesNotExist()

        // Drag vertically on left edge (brightness): remains visible after release, then hides after 2s
        rule.onRoot().performTouchInput {
            swipe(
                start = androidx.compose.ui.geometry.Offset(width * 0.16f, height * 0.60f),
                end = androidx.compose.ui.geometry.Offset(width * 0.16f, height * 0.36f),
                durationMillis = 150
            )
        }
        Thread.sleep(250)
        rule.onNodeWithTag("video_brightness_bar").assertIsDisplayed()
        Thread.sleep(900)
        rule.onNodeWithTag("video_brightness_bar").assertIsDisplayed()
        rule.waitUntil(3_000) { rule.onAllNodesWithTag("video_brightness_bar").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithTag("video_brightness_bar").assertDoesNotExist()

        // Drag vertically on right edge (volume): remains visible after release, then hides after 2s
        rule.onRoot().performTouchInput {
            swipe(
                start = androidx.compose.ui.geometry.Offset(width * 0.84f, height * 0.60f),
                end = androidx.compose.ui.geometry.Offset(width * 0.84f, height * 0.36f),
                durationMillis = 150
            )
        }
        Thread.sleep(250)
        rule.onNodeWithTag("video_volume_bar").assertIsDisplayed()
        Thread.sleep(900)
        rule.onNodeWithTag("video_volume_bar").assertIsDisplayed()
        rule.waitUntil(3_000) { rule.onAllNodesWithTag("video_volume_bar").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithTag("video_volume_bar").assertDoesNotExist()
    }

}
