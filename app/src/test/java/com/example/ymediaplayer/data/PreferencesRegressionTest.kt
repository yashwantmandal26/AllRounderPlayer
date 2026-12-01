package com.example.ymediaplayer.data

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Regression coverage for settings contracts. */
class PreferencesRegressionTest {
    private lateinit var storage: FakeSharedPreferences
    private lateinit var prefs: AppPreferences
    @Before fun prepare() { AppPreferences.clearCache(); storage = FakeSharedPreferences(); prefs = AppPreferences(storage) }
    @Test fun resetRestoresHdrDefault() {
        prefs.setHdrEnabled(false); prefs.resetAllSettingsToDefaults()
        assertTrue("Reset All should restore HDR=true", prefs.isHdrEnabled())
    }
    @Test fun resetRestoresSubtitleBackgroundDefault() {
        prefs.setSubtitleBackgroundEnabled(true); prefs.resetAllSettingsToDefaults()
        assertFalse("Reset All should restore subtitle background=false", prefs.isSubtitleBackgroundEnabled())
    }
    @Test fun resetAndDefaultSubtitleDesignSelectsDynamicCaption() {
        assertEquals("Fresh preferences should default to Dynamic Caption (3)", 3, prefs.getSubtitleDesign())
        prefs.saveSubtitleDesign(0)
        assertEquals("Manual subtitle style choice should persist", 0, prefs.getSubtitleDesign())
        prefs.resetAllSettingsToDefaults()
        assertEquals("Reset All should restore Dynamic Caption (3)", 3, prefs.getSubtitleDesign())
    }
    @Test fun resetRestoresCallPlaybackDefault() {
        assertFalse("Fresh preferences should pause & resume on calls/media (bypass=false)", prefs.isPlayDuringCallsEnabled())
        prefs.setPlayDuringCallsEnabled(true); prefs.resetAllSettingsToDefaults()
        assertFalse("Reset All should restore bypass play during calls/media=false", prefs.isPlayDuringCallsEnabled())
    }
    @Test fun pipDefaultsOffAndBackgroundPlayDefaultsOnAndBothReset() {
        assertFalse("Auto PiP should default to OFF", prefs.isAutoPipEnabled())
        assertTrue("Background Audio Play should default to ON", prefs.isBackgroundPlayEnabled())

        prefs.setAutoPipEnabled(true)
        prefs.setBackgroundPlayEnabled(false)
        assertTrue(prefs.isAutoPipEnabled())
        assertFalse(prefs.isBackgroundPlayEnabled())

        prefs.resetAllSettingsToDefaults()
        assertFalse("Reset All should restore Auto PiP=false", prefs.isAutoPipEnabled())
        assertTrue("Reset All should restore Background Audio Play=true", prefs.isBackgroundPlayEnabled())
    }
    @Test fun resetRestoresArtworkDefault() {
        prefs.setMusicArtworkStyle("VINYL")
        assertEquals("VINYL", prefs.getMusicArtworkStyle())
        for (removed in listOf("FULL_ART", "CASSETTE", "CYBER_ORB", "WAVE", "ECLIPSE", "SONIC_REACTOR")) {
            prefs.setMusicArtworkStyle(removed)
            assertEquals("Removed style $removed must normalize to CARD", "CARD", prefs.getMusicArtworkStyle())
        }
        prefs.setMusicArtworkStyle("VINYL")
        prefs.resetAllSettingsToDefaults()
        assertEquals("Reset All should restore artwork=CARD", "CARD", prefs.getMusicArtworkStyle())
    }
    @Test fun settingsSoundChoiceReachesExistingSpeakerProfile() {
        prefs.setVideoRouteSoundMode("speakers", "CINEMA")
        prefs.setVideoSoundMode("CLEAR_VOICE")
        assertEquals("Settings selection should reach the speaker profile used by playback", "CLEAR_VOICE", prefs.getVideoRouteSoundMode("speakers"))
    }
    @Test fun resetRestoresAudioAppearanceAndUpdaterWithoutDeletingLibraryData() {
        prefs.saveEqSettings("Custom", listOf(3f, 2f, 1f, 0f, -1f), 0.9f, 0.8f, false)
        prefs.setMusicSoundMode("CUSTOM")
        prefs.setUiCornerStyle("ROUND")
        prefs.setAutoCheckUpdatesEnabled(false)
        prefs.setSkippedUpdateTag("v99")
        prefs.toggleFavorite("video")
        // Android's JSONObject is a stub in local JVM tests; preserve serialized library data verbatim.
        val playlists = """{"Keep":["song"]}"""
        val bookmarks = """[{"pos":5000,"label":"Keep bookmark"}]"""
        storage.edit().putString("custom_playlists_json", playlists).putString("bookmarks_video", bookmarks).apply()
        prefs.saveVideoProgress("video", 20000L, 60000L)
        prefs.resetAllSettingsToDefaults()
        assertEquals("Flat", prefs.getEqPreset())
        assertEquals(listOf(0f, 0f, 0f, 0f, 0f), prefs.getEqBands())
        assertTrue(prefs.isEqEnabled())
        assertEquals("ORIGINAL", prefs.getMusicSoundMode())
        assertEquals("EXTRA", prefs.getUiCornerStyle())
        assertTrue(prefs.isAutoCheckUpdatesEnabled())
        assertNull(prefs.getSkippedUpdateTag())
        assertTrue(prefs.isFavorite("video"))
        assertEquals(playlists, storage.getString("custom_playlists_json", null))
        assertEquals(bookmarks, storage.getString("bookmarks_video", null))
        assertEquals(20000L, prefs.getVideoProgress("video"))
    }

    @Test fun resumePolicyAlwaysHonorsStartAndCompletedVideos() {
        prefs.saveVideoProgress("video", 20000L, 60000L)
        prefs.setResumeMode("START")
        assertEquals(0L, prefs.getVideoStartPosition("video"))
        prefs.setResumeMode("AUTO")
        assertEquals(20000L, prefs.getVideoStartPosition("video"))
        prefs.markCompleted("video", true)
        assertEquals(0L, prefs.getVideoStartPosition("video"))
    }

    @Test fun playbackHistoryInvalidatesOtherPreferenceReadersImmediately() {
        val storage = FakeSharedPreferences()
        val writer = AppPreferences(storage)
        val screenReader = AppPreferences(storage)
        val revision = screenReader.lastProgressUpdate.longValue
        writer.recordMusicPlayed("new-song")
        assertTrue(screenReader.lastProgressUpdate.longValue > revision)
        assertEquals(listOf("new-song"), screenReader.getRecentlyPlayedMusicUris())
    }

    @Test fun defaultsUsePinkAndCleanLightAndPreserveSavedValuesOnUpdate() {
        assertEquals("PINK", prefs.getPlayerTheme())
        assertEquals(
            com.example.ymediaplayer.theme.ThemeMode.CLEAN_LIGHT,
            com.example.ymediaplayer.theme.ThemeMode.fromString(null)
        )
        assertEquals(
            com.example.ymediaplayer.ui.PlayerTheme.PINK,
            com.example.ymediaplayer.ui.PlayerTheme.fromId("")
        )

        // Simulate upgrading from an older install that saved custom values without newer migration flags
        storage.edit()
            .putString("player_theme", "VIOLET")
            .putString("theme_mode", "OLED_BLACK")
            .putInt("subtitle_design", 1)
            .putString("music_artwork_style", "VINYL")
            .putStringSet("music_favorites", setOf("fav-track-1"))
            .apply()

        assertEquals("VIOLET", prefs.getPlayerTheme())
        assertEquals(1, prefs.getSubtitleDesign())
        assertEquals("VINYL", prefs.getMusicArtworkStyle())
        assertTrue(prefs.isMusicFavorite("fav-track-1"))
    }

    @Test fun onlineBadgeSeenOnceAndMusicPlayCountsIncrementLive() {
        assertFalse(prefs.hasSeenOnlineMusicBadge())
        prefs.markOnlineMusicBadgeSeen()
        assertTrue(prefs.hasSeenOnlineMusicBadge())

        val revBefore = prefs.lastProgressUpdate.longValue
        prefs.incrementPlayCount("ytmusic://track1")
        prefs.incrementPlayCount("ytmusic://track1")
        assertEquals(2, prefs.getPlayCount("ytmusic://track1"))
        assertTrue(prefs.lastProgressUpdate.longValue > revBefore)

        prefs.recordMusicPlayed("ytmusic://track1")
        assertFalse(prefs.getRecentlyPlayedMusicUris().contains("ytmusic://track1"))
    }

    @Test fun malformedOrShortEqBandsAlwaysReturnFiveBands() {
        storage.edit().putString("eq_bands", "2.5, -1.0").apply()
        assertEquals(listOf(2.5f, -1.0f, 0f, 0f, 0f), prefs.getEqBands())

        storage.edit().putString("eq_bands", "not-a-float,3.0").apply()
        assertEquals(listOf(0f, 0f, 0f, 0f, 0f), prefs.getEqBands())
    }

}
