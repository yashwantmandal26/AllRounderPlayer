package com.example.ymediaplayer.ui

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.example.ymediaplayer.player.MusicProcessingMode
import com.example.ymediaplayer.player.MusicSoundProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin

class HapticsAndSoundSwitchTest {

    @Test
    fun touchHapticUsesOneMsSoftPulseAndDeduplicatesDoubleTriggers() {
        assertEquals(1L, TOUCH_HAPTIC_DURATION_MS)
        resetTouchHapticDebounceForTest()

        assertTrue("First tap fires haptic", shouldFireTouchHaptic(nowMs = 1_000L))
        assertFalse("Nested/duplicate trigger within debounce window must be suppressed", shouldFireTouchHaptic(nowMs = 1_012L))
        assertFalse("Trigger still inside 35ms window must be suppressed", shouldFireTouchHaptic(nowMs = 1_034L))
        assertTrue("Distinct tap after 35ms debounce fires once", shouldFireTouchHaptic(nowMs = 1_035L))
    }

    @Test
    fun softTouchAmplitudeStaysGentleAndRespectsStrength() {
        assertEquals(56, resolveSoftTouchAmplitude(baseTouchAmplitude(HapticType.LIGHT), 1.0f))
        assertEquals(28, resolveSoftTouchAmplitude(baseTouchAmplitude(HapticType.LIGHT), 0.5f))
        assertTrue(resolveSoftTouchAmplitude(baseTouchAmplitude(HapticType.HEAVY), 1.0f) < 100)
    }

    @Test
    fun soundProcessorRespondsWithinTinyBufferAfterModeSwitch() {
        val processor = MusicSoundProcessor()
        processor.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        fun renderTone(freqHz: Double, frames: Int): ShortArray {
            val bytes = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frames) {
                val v = (sin(2.0 * Math.PI * freqHz * i / 48_000.0) * 10_000.0).toInt().toShort()
                bytes.putShort(v)
                bytes.putShort(v)
            }
            bytes.flip()
            processor.queueInput(bytes)
            val out = processor.output
            val result = ShortArray(out.remaining() / 2)
            out.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(result)
            return result
        }

        // First render 25ms in ORIGINAL (passthrough)
        val originalRms = rms(renderTone(220.0, 1_200))
        // Switch immediately to BASS_PUNCH and feed only a 25ms block
        processor.mode = MusicProcessingMode.BASS_PUNCH
        val bassRms = rms(renderTone(220.0, 1_200))
        assertTrue("Switching to BASS_PUNCH should noticeably boost 220Hz inside 25ms ($bassRms vs $originalRms)", bassRms > originalRms * 1.4)

        // Scaling strength down reduces wet boost smoothly
        processor.strength = 0.5f
        val halfBassRms = rms(renderTone(220.0, 1_200))
        assertTrue(
            "Half strength ($halfBassRms) should sit between original ($originalRms) and full boost ($bassRms)",
            halfBassRms > originalRms && halfBassRms < bassRms
        )
    }

    private fun rms(samples: ShortArray): Double {
        var sum = 0.0
        for (s in samples) {
            val d = s.toDouble()
            sum += d * d
        }
        return kotlin.math.sqrt(sum / samples.size.coerceAtLeast(1))
    }
}
