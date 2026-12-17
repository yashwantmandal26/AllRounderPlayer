package com.example.ymediaplayer.mycinema

import com.example.ymediaplayer.mycinema.data.*
import org.junit.Assert.*
import org.junit.Test

class TorrentAudioTest {
    @Test fun englishMicReleaseIgnoresLegacyProviderAndHindiFlag() {
        val source = TorrentSource(
            title = "Avengers.Doomsday.2026.V2.1080p.NEW.SOURCE.HDTS.CLEAN.English.Mic.Audio.x264-BOTHD",
            quality = "1080p", size = "4.46 GB", magnet = "", seeds = 1409,
            provider = "Torrentio Hindi", isHindi = true
        )
        assertFalse(source.hasHindi)
        assertFalse(source.copy(title = "Movie English Audio Hindi Subs").hasHindi)
        assertTrue(source.copy(title = "Movie HDTC Hindi 1080p").hasHindi)
        assertFalse(source.copy(title = "Movie Hindi", fileNameHint = "Movie.English.mkv").hasHindi)
    }

    @Test fun onlyMatchingAudioTracksUnlockFilteredActions() {
        assertFalse(matchesRequestedAudio("hi", null))
        assertFalse(matchesRequestedAudio("hi", emptyList()))
        assertFalse(matchesRequestedAudio("hi", listOf(audioLanguageName("und"))))
        assertFalse(matchesRequestedAudio("hi", listOf(audioLanguageName("eng"))))
        assertTrue(matchesRequestedAudio("hi", listOf(audioLanguageName("hin"))))
        assertTrue(matchesRequestedAudio("hi", listOf(audioLanguageName("hi-IN"))))
        assertTrue(matchesRequestedAudio(null, null))
        assertFalse(matchesRequestedAudio("dual", listOf("English", "English")))
        assertTrue(matchesRequestedAudio("dual", listOf("English", "Hindi")))
        assertEquals("Tamil", audioLanguageName("tam"))
    }
}
