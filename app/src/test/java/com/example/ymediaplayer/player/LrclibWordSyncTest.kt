package com.example.ymediaplayer.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrclibWordSyncTest {

    @Test
    fun parseLrc_extractsEnhancedWordTimestampsAndStripsInlineTags() {
        val lrc = "[00:12.00] <00:12.10>Hello <00:12.60>beautiful <00:13.20>world"
        val parsed = LrclibLyricsManager.parseLrc(lrc)
        assertEquals(1, parsed.size)
        val line = parsed[0]
        assertEquals(12_000L, line.timeMs)
        assertEquals("Hello beautiful world", line.text)
        assertEquals(3, line.words.size)
        assertEquals(12_100L, line.words[0].startMs)
        assertEquals("Hello", line.words[0].text)
        assertEquals(12_600L, line.words[1].startMs)
        assertEquals("beautiful", line.words[1].text)
        assertEquals(13_200L, line.words[2].startMs)
        assertEquals("world", line.words[2].text)
    }

    @Test
    fun resolveLineWords_interpolatesMonotonicWordsAndCapsInstrumentalGaps() {
        val lines = listOf(
            LyricLine(timeMs = 10_000L, text = "Short a symphony"),
            LyricLine(timeMs = 40_000L, text = "Next verse")
        )
        val words = LrclibLyricsManager.resolveLineWords(lines, 0, trackDurationMs = 120_000L)
        assertEquals(3, words.size)
        assertEquals(10_000L, words[0].startMs)
        assertTrue(words[0].endMs <= words[1].startMs)
        assertTrue(words[1].endMs <= words[2].startMs)
        // Must not stretch a 3-word line across a 30s instrumental gap
        assertTrue("Line vocal span should stay natural (ended at ${words[2].endMs})", words[2].endMs < 18_000L)
        // Longer word "symphony" should receive a longer duration than "a"
        val lenA = words[1].endMs - words[1].startMs
        val lenSymphony = words[2].endMs - words[2].startMs
        assertTrue("Longer word must get longer duration ($lenSymphony > $lenA)", lenSymphony > lenA)
    }

    @Test
    fun resolveLineWords_preservesExactSyllableMergedWordTimings() {
        val exactWords = listOf(
            LyricWord(startMs = 15_120L, endMs = 15_480L, text = "Isn't"),
            LyricWord(startMs = 15_490L, endMs = 15_920L, text = "she"),
            LyricWord(startMs = 15_930L, endMs = 16_650L, text = "lovely")
        )
        val lines = listOf(
            LyricLine(
                timeMs = 15_100L,
                endTimeMs = 17_000L,
                text = "Isn't she lovely",
                words = exactWords
            )
        )
        val resolved = LrclibLyricsManager.resolveLineWords(lines, 0, trackDurationMs = 180_000L)
        assertEquals(exactWords, resolved)
    }

    @Test
    fun resolveLineWords_respectsExplicitEndTimeMsForSyncedLines() {
        val lines = listOf(
            LyricLine(timeMs = 20_000L, endTimeMs = 23_500L, text = "Hold the night"),
            LyricLine(timeMs = 35_000L, endTimeMs = 38_000L, text = "Next line")
        )
        val resolved = LrclibLyricsManager.resolveLineWords(lines, 0, trackDurationMs = 180_000L)
        assertEquals(3, resolved.size)
        assertTrue(resolved.first().startMs >= 20_000L)
        assertTrue(resolved.last().endMs <= 23_500L)
    }

    @Test
    fun resolveLineWords_extendsExplicitVocalEndForSlowHeldPhrasesAndIndicScript() {
        val lines = listOf(
            LyricLine(
                timeMs = 180_000L,
                endTimeMs = 186_000L,
                text = "सुकूँ आए दुनिया है क्या"
            )
        )
        val resolved = LrclibLyricsManager.resolveLineWords(lines, 0, trackDurationMs = 315_000L)
        assertEquals(5, resolved.size)
        // Held 6-second explicit phrase should span ~94% instead of cutting short around 2.8s
        assertTrue("Held phrase end (${resolved.last().endMs}) should track near endTimeMs", resolved.last().endMs >= 185_000L)
        val lenDuniya = resolved[2].endMs - resolved[2].startMs
        val lenHai = resolved[3].endMs - resolved[3].startMs
        assertTrue("Longer Hindi word 'दुनिया' ($lenDuniya) > 'है' ($lenHai)", lenDuniya > lenHai)
    }

    @Test
    fun isDegenerateTimingFeed_rejectsPackedAppleTtmlTimings() {
        val packed = listOf(
            LyricLine(timeMs = 43_136L, endTimeMs = 43_188L, text = "Kabil e tareef tu tareef tu"),
            LyricLine(timeMs = 43_188L, endTimeMs = 43_253L, text = "Apsaraon jaisi hoo ba hoo"),
            LyricLine(timeMs = 43_253L, endTimeMs = 43_331L, text = "Dikhe nigahon ko tu koo ba koo"),
            LyricLine(timeMs = 43_331L, endTimeMs = 43_396L, text = "Tera asar har dam roo ba roo")
        )
        assertTrue(LrclibLyricsManager.isDegenerateTimingFeed(packed))

        val normal = listOf(
            LyricLine(timeMs = 10_000L, endTimeMs = 13_400L, text = "First natural singing line"),
            LyricLine(timeMs = 13_500L, endTimeMs = 17_100L, text = "Second natural singing line"),
            LyricLine(timeMs = 17_300L, endTimeMs = 21_000L, text = "Third natural singing line"),
            LyricLine(timeMs = 21_200L, endTimeMs = 25_000L, text = "Fourth natural singing line")
        )
        assertTrue(!LrclibLyricsManager.isDegenerateTimingFeed(normal))
    }
}
