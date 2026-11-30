package com.example.ymediaplayer.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioReactorTest {

    @Test
    fun smoothEma_risesAndDecaysWithoutStepJumps() {
        val risen = AudioReactor.smoothEma(previous = 0.1f, target = 1.0f, attackAlpha = 0.25f, releaseAlpha = 0.10f)
        assertTrue(risen > 0.1f && risen < 0.5f)
        assertEquals(0.325f, risen, 0.001f)

        val decayed = AudioReactor.smoothEma(previous = 0.8f, target = 0.0f, attackAlpha = 0.25f, releaseAlpha = 0.10f)
        assertEquals(0.72f, decayed, 0.001f)

        assertEquals(1.0f, AudioReactor.smoothEma(1.0f, 5.0f), 0.0001f)
        assertEquals(0.0f, AudioReactor.smoothEma(0.0f, -2.0f), 0.0001f)
    }

    @Test
    fun spatialSmooth3_smoothsNeighborsAndSupportsCircularWrap() {
        val spike = floatArrayOf(0f, 0f, 1f, 0f, 0f)
        val linear = AudioReactor.spatialSmooth3(spike, wrap = false)
        assertEquals(0.2f, linear[1], 0.001f)
        assertEquals(0.6f, linear[2], 0.001f)
        assertEquals(0.2f, linear[3], 0.001f)

        val edgeSpike = floatArrayOf(1f, 0f, 0f, 0f)
        val wrapped = AudioReactor.spatialSmooth3(edgeSpike, wrap = true)
        assertEquals(0.6f, wrapped[0], 0.001f)
        assertEquals(0.2f, wrapped[1], 0.001f)
        assertEquals(0.2f, wrapped[3], 0.001f)
    }

    @Test
    fun reset_clearsReactorState() {
        AudioReactor.reset()
        assertEquals(0f, AudioReactor.energy.value, 0.0001f)
        assertEquals(0f, AudioReactor.bassPulse.value, 0.0001f)
        assertEquals(AudioReactor.NUM_BANDS, AudioReactor.bands.value.size)
        assertEquals(AudioReactor.SPECTRUM_BINS, AudioReactor.spectrum.value.size)
        assertEquals(AudioReactor.WAVEFORM_POINTS, AudioReactor.waveformData.value.size)
        assertTrue(AudioReactor.bands.value.all { it == 0f })
        assertTrue(AudioReactor.spectrum.value.all { it == 0f })
        assertTrue(AudioReactor.waveformData.value.all { it == 0f })
    }

    @Test
    fun consumerRefcount_doesNotUnderflowAndGatesPcmWork() {
        AudioReactor.reset()
        AudioReactor.releaseConsumer()
        AudioReactor.acquireConsumer()
        AudioReactor.releaseConsumer()
        val buf = java.nio.ByteBuffer.allocateDirect(64).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        while (buf.hasRemaining()) buf.putShort(12000)
        buf.flip()
        AudioReactor.onAudioPcmBuffer(buf, 2)
        assertEquals(0f, AudioReactor.energy.value, 0.0001f)
    }

    @Test
    fun bassToneImpulse_producesStrongLowFrequencyContrast() {
        AudioReactor.reset()
        AudioReactor.acquireConsumer()
        try {
            val sampleRate = 44100
            val frames = 1024
            val buf = java.nio.ByteBuffer.allocateDirect(frames * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frames) {
                val s = (kotlin.math.sin(2.0 * Math.PI * 65.0 * i / sampleRate) * 26000.0).toInt().toShort()
                buf.putShort(s)
                buf.putShort(s)
            }
            buf.flip()
            AudioReactor.onAudioPcmBuffer(buf, 2)
            val deadline = System.currentTimeMillis() + 1000L
            while (AudioReactor.bassPulse.value < 0.35f && System.currentTimeMillis() < deadline) {
                Thread.sleep(15)
            }
            val spec = AudioReactor.spectrum.value
            val lowPeak = spec.take(12).maxOrNull() ?: 0f
            val highTail = spec.takeLast(12).average().toFloat()
            assertTrue("65Hz tone must strongly excite bassPulse (got ${AudioReactor.bassPulse.value})", AudioReactor.bassPulse.value > 0.35f)
            assertTrue("65Hz tone must spike low spectrum bins (lowPeak=$lowPeak, highTail=$highTail)", lowPeak > 0.5f && lowPeak > highTail + 0.35f)
        } finally {
            AudioReactor.releaseConsumer()
            AudioReactor.reset()
        }
    }
}
