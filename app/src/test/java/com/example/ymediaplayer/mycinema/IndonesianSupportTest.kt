package com.example.ymediaplayer.mycinema

import com.example.ymediaplayer.mycinema.data.TorrentScraperClient
import com.example.ymediaplayer.mycinema.data.TorrentSource
import com.example.ymediaplayer.player.OnlineSubtitleManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class IndonesianSupportTest {

    @Test
    fun cleanMediaTitleStripsEpisodeCodesForSeries() {
        assertEquals("Breaking Bad", OnlineSubtitleManager.cleanMediaTitle("Breaking.Bad.S01E02.1080p.BluRay.x264"))
        assertEquals("Stranger Things", OnlineSubtitleManager.cleanMediaTitle("Stranger Things S04E01"))
        assertEquals("Dark", OnlineSubtitleManager.cleanMediaTitle("Dark.2x03.WEB-DL.mkv"))
    }

    @Test
    fun subtitleUrlsHandleMoviesAndSeriesCorrectly() {
        assertEquals(
            "https://opensubtitles-v3.strem.io/subtitles/movie/tt0468569.json",
            OnlineSubtitleManager.buildStremioSubtitleUrl("tt0468569", isSeries = false, season = null, episode = null)
        )
        assertEquals(
            "https://opensubtitles-v3.strem.io/subtitles/series/tt0903747:1:2.json",
            OnlineSubtitleManager.buildStremioSubtitleUrl("tt0903747", isSeries = true, season = 1, episode = 2)
        )
        assertEquals(
            "https://rest.opensubtitles.org/search/imdbid-0468569/sublanguageid-ind",
            OnlineSubtitleManager.buildRestOpenSubtitlesIndonesianUrl("tt0468569", isSeries = false, season = null, episode = null)
        )
        assertEquals(
            "https://rest.opensubtitles.org/search/imdbid-0903747/season-1/episode-2/sublanguageid-ind",
            OnlineSubtitleManager.buildRestOpenSubtitlesIndonesianUrl("tt0903747", isSeries = true, season = 1, episode = 2)
        )
    }

    @Test
    fun parseRestOpenSubtitlesJsonExtractsIndonesianSubtitles() {
        val json = """
            [
              {
                "IDSubtitleFile": "1959234519",
                "SubFileName": "Breaking.Bad.S01E01.Indonesian.srt",
                "SubDownloadLink": "https://dl.opensubtitles.org/en/download/src-api/vrf-123/filead/1959234519.gz",
                "ISO639": "id",
                "SubLanguageID": "ind",
                "MovieReleaseName": "Breaking.Bad.S01E01.720p.BluRay"
              }
            ]
        """.trimIndent()
        val parsed = OnlineSubtitleManager.parseRestOpenSubtitlesJson(json)
        assertEquals(1, parsed.size)
        assertEquals("Indonesian", parsed[0].languageName)
        assertEquals("ind", parsed[0].languageCode)
        assertEquals("Breaking.Bad.S01E01.Indonesian.srt", parsed[0].fileName)
        assertEquals("Breaking.Bad.S01E01.720p.BluRay", parsed[0].releaseName)
    }

    @Test
    fun maybeGunzipBytesDecompressesGzipAndPreservesPlainSrt() {
        val srtText = "1\n00:00:01,000 --> 00:00:03,000\nHalo dunia\n"
        val plainBytes = srtText.toByteArray(Charsets.UTF_8)
        assertEquals(srtText, OnlineSubtitleManager.maybeGunzipBytes(plainBytes).toString(Charsets.UTF_8))

        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(plainBytes) }
        val gzipped = baos.toByteArray()
        assertEquals(srtText, OnlineSubtitleManager.maybeGunzipBytes(gzipped).toString(Charsets.UTF_8))
    }

    @Test
    fun languageCodeToNameMapsAllIndonesianCodes() {
        for (code in listOf("ind", "id", "in", "id-id", "indonesian")) {
            assertEquals("Indonesian", OnlineSubtitleManager.languageCodeToName(code))
        }
    }

    @Test
    fun torrentSourceAndScraperDetectIndonesianWithoutFalsePositives() {
        val positiveTitles = listOf(
            "Street.Fighter.2026.1080p.Indonesian.WEB-DL.mkv",
            "Stranger.Things.S01E01.Sub.Indo.720p",
            "The.Raid.2011.Bahasa.Indonesia.1080p",
            "Movie.2026.[ID].1080p.mkv",
            "Movie.2026.Indo.Dub.mkv",
            "🇮🇩 Movie 2026 1080p"
        )
        for (title in positiveTitles) {
            val src = TorrentSource(title = title, quality = "1080p", size = "1 GB", magnet = "magnet:?xt=urn:btih:0123", seeds = 10)
            assertTrue("Expected hasIndonesian=true for: $title", src.hasIndonesian)
            assertTrue("Expected INDONESIAN_REGEX match for: $title", TorrentScraperClient.INDONESIAN_REGEX.matcher(title).find())
        }

        val negativeTitles = listOf(
            "Rear.Window.1954.1080p.BluRay.mkv",
            "Indian.Summer.2026.1080p.WEB-DL.mkv",
            "Indoor.Sports.2026.720p.mkv"
        )
        for (title in negativeTitles) {
            val src = TorrentSource(title = title, quality = "1080p", size = "1 GB", magnet = "magnet:?xt=urn:btih:0123", seeds = 10)
            assertFalse("Expected hasIndonesian=false for: $title", src.hasIndonesian)
            assertFalse("Expected INDONESIAN_REGEX NOT to match: $title", TorrentScraperClient.INDONESIAN_REGEX.matcher(title).find())
        }
    }
}
