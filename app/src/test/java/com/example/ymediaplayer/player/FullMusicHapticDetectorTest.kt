package com.example.ymediaplayer.player

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test

class FullMusicHapticDetectorTest {
    private fun detect(audio: (Double) -> Double): List<Pair<Long, HapticSignal>> {
        val detector = MusicHapticDetector().apply { configure(48000, 2) }
        val events = mutableListOf<Pair<Long, HapticSignal>>()
        repeat(96000) { frame -> repeat(2) { channel ->
            detector.sample(audio(frame / 48000.0) * if (channel == 0) 1 else -1,
                channel, frame * 1_000_000L / 48000)?.let {
                events.add(detector.impactTimeUs to requireNotNull(detector.signal))
            }
        } }
        return events
    }

    @Test fun percussionAndBassBothProduceAudioDrivenImpactsWithoutDuplicateKicks() {
        val events = detect { time ->
            val age = time - 0.4
            val clickAge = time - 1.1
            when {
                age in 0.0..0.16 -> 0.6 * exp(-age * 22) * sin(2 * PI * 65 * age)
                clickAge in 0.0..0.01 -> 0.6 * sin(2 * PI * 4000 * clickAge)
                else -> 0.0
            }
        }.filter { !it.second.texture }
        assertEquals(events.toString(), 2, events.size)
        assertEquals(HapticShape.PUNCH, events[0].second.shape)
        assertTrue(events[0].first in 390_000L..420_000L)
        assertTrue(events[1].second.impact in listOf(CinemaImpact.TAP, CinemaImpact.TICK))
        assertTrue(events[1].first in 1_095_000L..1_115_000L)
    }

    @Test fun sustainedMusicIncludesRumbleAndRisingSwellsWithASilentTail() {
        val events = detect { time ->
            if (time in 0.25..1.25) (0.10 + 0.45 * (time - 0.25)) * sin(2 * PI * 65 * time) else 0.0
        }
        val textures = events.filter { it.second.texture }
        assertTrue("Music needs sustained envelopes", textures.size >= 6)
        assertTrue(textures.any { it.second.shape == HapticShape.SWELL })
        assertTrue(textures.last().first < 1_350_000L)
        assertTrue(textures.last().second.amplitudes.max() > textures.first().second.amplitudes.max())
    }

    @Test fun silenceAndInvalidSamplesStayQuiet() {
        assertTrue(detect { 0.0 }.isEmpty())
        assertTrue(detect { Double.NaN }.isEmpty())
    }

    @Test fun modulatedMidrangeProducesGrainInsteadOfOnlyBassEffects() {
        val events = detect { time ->
            if (time in 0.25..1.25) {
                val amplitude = if ((time * 100).toInt() % 2 == 0) 0.6 else 0.08
                amplitude * sin(2 * PI * 400 * time)
            } else 0.0
        }
        assertTrue("Expected textured midrange: ${events.map { it.second.shape }}",
            events.any { it.second.texture && it.second.shape == HapticShape.GRAIN })
        assertTrue(events.filter { it.second.texture }.all { it.first < 1_350_000L })
    }
}
