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
    @Test fun hapticsTogglePersistsAndPlaybackSurvivesSeekAndPause() {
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
        rule.onNodeWithTag("video_more_playlist").assertIsDisplayed().performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("Playlist", substring = true)
    }

}
