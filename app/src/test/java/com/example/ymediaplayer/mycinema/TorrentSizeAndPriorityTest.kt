package com.example.ymediaplayer.mycinema

import com.example.ymediaplayer.mycinema.data.TorrentScraperClient
import com.example.ymediaplayer.mycinema.data.TorrentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TorrentSizeAndPriorityTest {

    @Test
    fun parseFileSizeLabelIgnoresAudioKbpsAndExtractsRealMovieSize() {
        val sample1 = "Spider Man Brand New Day (2026) HQ HDRip - 1080p - x264 - [Tamil + Telugu + Hindi + Eng] - (DD+5.1 - 384Kbps)\n👤 107 💾 1.85 GB ⚙️ Torrentio"
        assertEquals("1.85 GB", TorrentScraperClient.parseFileSizeLabel(sample1))

        val sample2 = "Spider Man Brand New Day (2026) HQ HDRip - 720p - x264 - [Tamil + Telugu + Hindi + Eng] - (DD+5.1 - 192Kbps)\n👤 22 💾 890 MB ⚙️ Torrentio"
        assertEquals("890 MB", TorrentScraperClient.parseFileSizeLabel(sample2))

        val sampleNoSize = "Movie (2026) 1080p DD+5.1 384Kbps"
        assertEquals("—", TorrentScraperClient.parseFileSizeLabel(sampleNoSize))
    }

    @Test
    fun languagePriorityRankOrdersHindiFirstThenEnglishBeforeOthersAndIndonesian() {
        val hindi = TorrentSource("Movie Hindi", "1080P", "1.5 GB", 0L, "magnet:?xt=urn:btih:aaa", seeds = 10, isHindi = true)
        val english = TorrentSource("Movie English", "1080P", "1.5 GB", 0L, "magnet:?xt=urn:btih:bbb", seeds = 100, isEnglish = true)
        val tamil = TorrentSource("Movie Tamil", "1080P", "1.5 GB", 0L, "magnet:?xt=urn:btih:ccc", seeds = 200, isTamil = true)
        val indo = TorrentSource("Movie Sub Indo", "1080P", "1.5 GB", 0L, "magnet:?xt=urn:btih:ddd", seeds = 500, isIndonesian = true)

        assertTrue(hindi.languagePriorityRank < english.languagePriorityRank)
        assertTrue(english.languagePriorityRank < tamil.languagePriorityRank)
        assertTrue(tamil.languagePriorityRank < indo.languagePriorityRank)
        assertTrue(indo.isIndonesianOnly)
    }

    @Test
    fun fastDownloadRankingPrefersAtLeast1080pWithHighSeedsAndReasonableSize() {
        val fast1080p = TorrentSource(
            title = "Movie 2026 Hindi 1080p WEB-DL",
            quality = "1080P",
            size = "2.1 GB",
            magnet = "magnet:?xt=urn:btih:111",
            seeds = 250,
            peers = 40,
            isHindi = true
        )
        val hugeSlow4k = TorrentSource(
            title = "Movie 2026 Hindi 2160p REMUX",
            quality = "2160P",
            size = "45.0 GB",
            magnet = "magnet:?xt=urn:btih:222",
            seeds = 280,
            peers = 40,
            isHindi = true
        )
        val highSeed720p = TorrentSource(
            title = "Movie 2026 Hindi 720p WEB-DL",
            quality = "720P",
            size = "900 MB",
            magnet = "magnet:?xt=urn:btih:333",
            seeds = 600,
            peers = 50,
            isHindi = true
        )
        val smallLowSeed = TorrentSource(
            title = "Movie 2026 Hindi 1080p Sample",
            quality = "1080P",
            size = "220 MB",
            magnet = "magnet:?xt=urn:btih:444",
            seeds = 2,
            peers = 1,
            isHindi = true
        )

        assertTrue(fast1080p.fastQualityTier == 0)
        assertTrue(fast1080p.fastQualityTier < highSeed720p.fastQualityTier)
        assertTrue(fast1080p.fastDownloadScore > hugeSlow4k.fastDownloadScore)
        assertTrue(smallLowSeed.isSmallAndVeryLowSeed)
    }
}
