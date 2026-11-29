package com.example.ymediaplayer.player

import android.media.AudioManager
import android.net.Uri
import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import java.nio.ByteBuffer
import java.nio.ByteOrder

class VinylScratchAudioTest {

    @Test
    fun `hermite4 interpolates midpoint smoothly without discontinuity`() {
        val mid = hermite4(0f, 100f, 200f, 300f, 0.5f)
        assertEquals(150f, mid, 0.5f)
        assertEquals(100f, hermite4(0f, 100f, 200f, 300f, 0f), 0.01f)
        assertEquals(200f, hermite4(0f, 100f, 200f, 300f, 1f), 0.01f)
    }

    @Test
    fun `LiveScratchPcmRing captures live PCM for virtual URIs and serves backward seek reads`() {
        LiveScratchPcmRing.reset()
        val ytUri = mock(Uri::class.java).apply {
            org.mockito.Mockito.`when`(this.toString()).thenReturn("ytmusic://test_track_01")
        }

        LiveScratchPcmRing.onTrackChanged(ytUri, startPosMs = 10_000L)

        // Push 1 second (44100 stereo frames) of deterministic ascending ramp starting at 10_000ms
        val rate = 44_100
        val channels = 2
        val totalFrames = rate
        val buf = ByteBuffer.allocate(totalFrames * channels * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until totalFrames) {
            val s = ((i % 2000) * 10).toShort()
            buf.putShort(s)
            buf.putShort(s)
        }
        buf.flip()

        LiveScratchPcmRing.pushPcm(buf, channelCount = channels, rate = rate, encoding = C.ENCODING_PCM_16BIT)

        assertTrue(LiveScratchPcmRing.hasFramesFor(ytUri))

        // Seek backwards into captured segment and verify buffered samples stay intact
        LiveScratchPcmRing.onSeek(10_400L)
        assertTrue(LiveScratchPcmRing.hasFramesFor(ytUri))

        // Sample reading backwards across captured timestamps (10_600 -> 10_200 -> 10_050 ms)
        val lateSample = LiveScratchPcmRing.sampleHermite(ytUri, 10_600.0, 0)
        val midSample = LiveScratchPcmRing.sampleHermite(ytUri, 10_200.0, 0)
        val earlySample = LiveScratchPcmRing.sampleHermite(ytUri, 10_050.0, 1)
        assertNotNull(lateSample)
        assertNotNull(midSample)
        assertNotNull(earlySample)

        // Different track URI cannot accidentally read stale samples
        val otherUri = mock(Uri::class.java).apply {
            org.mockito.Mockito.`when`(this.toString()).thenReturn("jiosaavn://other")
        }
        assertNull(LiveScratchPcmRing.sampleHermite(otherUri, 10_200.0, 0))
        LiveScratchPcmRing.reset()
    }

    @Test
    fun `EarphoneVolumeGuard pauses at 60 percent with warning and unlocks on second attempt`() {
        EarphoneVolumeGuard.reset()

        // Below 60% is always allowed without warning
        val below = EarphoneVolumeGuard.evaluateVolumeChange(0.45f, earphonesActive = true, isContinuousDrag = true)
        assertEquals(0.45f, below.allowedRatio, 0.001f)
        assertEquals(false, below.triggeredWarning)

        // First push past 60% pauses at 0.60 and triggers warning
        val firstPush = EarphoneVolumeGuard.evaluateVolumeChange(0.75f, earphonesActive = true, isContinuousDrag = true)
        assertEquals(0.60f, firstPush.allowedRatio, 0.001f)
        assertEquals(true, firstPush.triggeredWarning)

        // Continuing the same continuous drag stays capped at 60% without spamming warning
        val stillDragging = EarphoneVolumeGuard.evaluateVolumeChange(0.90f, earphonesActive = true, isContinuousDrag = true)
        assertEquals(0.60f, stillDragging.allowedRatio, 0.001f)
        assertEquals(false, stillDragging.triggeredWarning)

        // Release finger, then try volume up a second time -> unlocks above 60%
        EarphoneVolumeGuard.onDragEnded()
        val secondTry = EarphoneVolumeGuard.evaluateVolumeChange(0.82f, earphonesActive = true, isContinuousDrag = true)
        assertEquals(0.82f, secondTry.allowedRatio, 0.001f)
        assertEquals(false, secondTry.triggeredWarning)

        // Lowering below 50% re-arms the 60% safety lock
        EarphoneVolumeGuard.onDragEnded()
        EarphoneVolumeGuard.evaluateVolumeChange(0.40f, earphonesActive = true, isContinuousDrag = true)
        val rearmedPush = EarphoneVolumeGuard.evaluateVolumeChange(0.72f, earphonesActive = true, isContinuousDrag = false)
        assertEquals(0.60f, rearmedPush.allowedRatio, 0.001f)
        assertEquals(true, rearmedPush.triggeredWarning)

        // Phone speaker (earphonesActive = false) bypasses limit cleanly
        val speakerPush = EarphoneVolumeGuard.evaluateVolumeChange(0.95f, earphonesActive = false, isContinuousDrag = false)
        assertEquals(0.95f, speakerPush.allowedRatio, 0.001f)
        assertEquals(false, speakerPush.triggeredWarning)

        EarphoneVolumeGuard.reset()
    }

    @Test
    fun `PlaybackInterruptionTracker pauses on calls and other media and auto-resumes unless bypassed`() {
        val tracker = PlaybackInterruptionTracker(initialBypass = false)

        // Incoming phone call (AUDIOFOCUS_LOSS_TRANSIENT) pauses playing track and enables watch
        val callAction = tracker.onFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, isCurrentlyPlaying = true, duckingEnabled = true)
        assertTrue(callAction.shouldPause)
        assertTrue(tracker.shouldMonitorExternalAudioStop())

        // Call ends -> AUDIOFOCUS_GAIN resumes playback cleanly
        val gainAfterCall = tracker.onFocusChange(AudioManager.AUDIOFOCUS_GAIN, isCurrentlyPlaying = false, duckingEnabled = true)
        assertTrue(gainAfterCall.shouldResume)

        // Another media app starts -> AUDIOFOCUS_LOSS pauses playback too and watches for external stop
        val otherAppLoss = tracker.onFocusChange(AudioManager.AUDIOFOCUS_LOSS, isCurrentlyPlaying = true, duckingEnabled = true)
        assertTrue(otherAppLoss.shouldPause)
        assertTrue(tracker.shouldMonitorExternalAudioStop())

        // User manually pauses during interruption -> auto-resume must stay cancelled
        tracker.onUserManualPause()
        assertEquals(false, tracker.shouldMonitorExternalAudioStop())
        val gainAfterManualPause = tracker.onFocusChange(AudioManager.AUDIOFOCUS_GAIN, isCurrentlyPlaying = false, duckingEnabled = true)
        assertEquals(false, gainAfterManualPause.shouldResume)

        // Bypass enabled in Settings -> never pause during calls or other media
        tracker.onUserManualPlay()
        tracker.onBypassChanged(true)
        val bypassAction = tracker.onFocusChange(AudioManager.AUDIOFOCUS_LOSS, isCurrentlyPlaying = true, duckingEnabled = true)
        assertEquals(false, bypassAction.shouldPause)
        assertEquals(false, tracker.shouldMonitorExternalAudioStop())
    }
}
