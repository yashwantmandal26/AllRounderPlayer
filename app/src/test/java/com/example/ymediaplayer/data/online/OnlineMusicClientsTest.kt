package com.example.ymediaplayer.data.online

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class OnlineMusicClientsTest {

    private fun mockUri(scheme: String, lastSegment: String?): Uri =
        mock(Uri::class.java).apply {
            `when`(this.scheme).thenReturn(scheme)
            `when`(this.lastPathSegment).thenReturn(lastSegment)
        }

    @Test
    fun `PlayerClient selects matching headers and range limits for googlevideo URLs`() {
        val androidVrUrl = "https://rr1---sn-cvh7knek.googlevideo.com/videoplayback?c=ANDROID_VR&cver=1.65.10&clen=4194304"
        val vrClient = PlayerClient.forStreamUrl(androidVrUrl)
        assertEquals("ANDROID_VR", vrClient.clientName)
        assertTrue(vrClient.mediaHeaders()["User-Agent"].orEmpty().contains("vr.oculus"))
        assertNull(vrClient.mediaHeaders()["Origin"])
        assertEquals(512L * 1024L, PlayerClient.rangeBytesFor(androidVrUrl))

        val webRemixUrl = "https://rr2---sn-abcd.googlevideo.com/videoplayback?c=WEB_REMIX&cver=1.20260707.12.00&clen=5242880"
        val webClient = PlayerClient.forStreamUrl(webRemixUrl)
        assertEquals("WEB_REMIX", webClient.clientName)
        assertEquals("https://music.youtube.com", webClient.mediaHeaders()["Origin"])
        assertEquals("https://music.youtube.com/", webClient.mediaHeaders()["Referer"])
        assertEquals(1024L * 1024L, PlayerClient.rangeBytesFor(webRemixUrl))

        val nonGoogleUrl = "https://aac.saavncdn.com/123/abc_320.mp4"
        assertEquals(Long.MAX_VALUE, PlayerClient.rangeBytesFor(nonGoogleUrl))
    }

    @Test
    fun `virtual online track URIs validate scheme and extract track IDs`() {
        val ytUri = mockUri("ytmusic", "dQw4w9WgXcQ")
        assertTrue(YouTubeInnertubeClient.isYouTubeMusicUri(ytUri))
        assertFalse(JioSaavnClient.isJioSaavnUri(ytUri))
        assertEquals("dQw4w9WgXcQ", YouTubeInnertubeClient.extractVideoId(ytUri))

        val saavnUri = mockUri("jiosaavn", "5xceLLNe")
        assertTrue(JioSaavnClient.isJioSaavnUri(saavnUri))
        assertFalse(YouTubeInnertubeClient.isYouTubeMusicUri(saavnUri))
        assertEquals("5xceLLNe", JioSaavnClient.extractTrackId(saavnUri))

        val httpUri = mockUri("https", "song.mp3")
        assertFalse(YouTubeInnertubeClient.isYouTubeMusicUri(httpUri))
        assertFalse(JioSaavnClient.isJioSaavnUri(httpUri))
        assertNull(YouTubeInnertubeClient.extractVideoId(httpUri))
        assertNull(JioSaavnClient.extractTrackId(httpUri))
    }

    @Test
    fun `stableNegativeId stays negative and distinct across sources`() {
        val ytId = stableNegativeId("ytm:abc123")
        val saavnId = stableNegativeId("saavn:abc123")
        assertTrue(ytId < 0L)
        assertTrue(saavnId < 0L)
        assertNotEquals(ytId, saavnId)
        assertEquals(ytId, stableNegativeId("ytm:abc123"))
    }

    @Test
    fun `online sources list JioSaavn first and expose timeframe windows on Trending`() {
        assertEquals(listOf(OnlineMusicSource.JIOSAAVN, OnlineMusicSource.YOUTUBE_MUSIC), OnlineMusicSource.entries)
        assertFalse(OnlineVibeFilter.entries.any { it.name == "TOP_10" })
        assertTrue(OnlineVibeFilter.TRENDING.supportsWindow)
        assertFalse(OnlineVibeFilter.NEW_RELEASES.supportsWindow)
        assertEquals(listOf(OnlineChartWindow.DAY, OnlineChartWindow.WEEK, OnlineChartWindow.MONTH), OnlineChartWindow.entries)
        assertEquals(4, OnlineSearchTab.entries.size)
        assertTrue(OnlineLanguage.entries.any { it == OnlineLanguage.HINDI && it.saavnLang == "hindi" })
    }

    @Test
    fun `OnlineSongDetailsFetcher formats release dates, artist credits, and counts cleanly`() {
        assertEquals(
            listOf("Arijit Singh", "Shreya Ghoshal", "Pritam"),
            OnlineSongDetailsFetcher.splitArtistNames("Arijit Singh, Shreya Ghoshal feat. Pritam & arijit singh")
        )
        assertEquals(emptyList<String>(), OnlineSongDetailsFetcher.splitArtistNames("<unknown>"))
        assertEquals("14 Aug 2024", OnlineSongDetailsFetcher.formatDateLabel("2024-08-14T00:00:00Z"))
        assertEquals("2024", OnlineSongDetailsFetcher.formatDateLabel("2024"))
        assertEquals("12.5M", OnlineSongDetailsFetcher.formatCompactCount(12_500_000L))
        assertEquals("840K", OnlineSongDetailsFetcher.formatCompactCount(840_000L))
        assertEquals("Singer", OnlineSongDetailsFetcher.formatRole("primary_artists"))
        assertEquals("Lyrics", OnlineSongDetailsFetcher.formatRole("lyricist"))
        assertEquals("Music", OnlineSongDetailsFetcher.formatRole("music"))

        val details = RichSongDetails(
            title = "Kesariya",
            movieOrAlbum = "Brahmastra",
            releaseDate = "17 Jul 2022",
            artists = listOf(SongArtistCredit("Arijit Singh", "Singer", "https://example.com/arijit.jpg"))
        )
        assertEquals("Brahmastra", details.movieOrAlbum)
        assertEquals(1, details.artists.size)
        assertEquals("https://example.com/arijit.jpg", details.artists.first().avatarUrl)
        assertEquals(com.example.ymediaplayer.ui.PlayerTheme.PINK, com.example.ymediaplayer.ui.PlayerTheme.fromId("PINK"))
        assertEquals(com.example.ymediaplayer.ui.PlayerTheme.PINK, com.example.ymediaplayer.ui.PlayerTheme.fromId("rose"))
        assertEquals(
            "https://lh3.googleusercontent.com/abc=w544-h544-l90-rj",
            OnlineSongDetailsFetcher.upscaleArtistAvatar("https://lh3.googleusercontent.com/abc=w60-h60-l90-rj")
        )
        assertEquals(
            "https://c.saavncdn.com/artists/Arijit_500x500.jpg",
            OnlineSongDetailsFetcher.upscaleArtistAvatar("http://c.saavncdn.com/artists/Arijit_150x150.jpg")
        )
    }

    @Test
    fun `OnlineTrackStoreCodec enforces 100-song newest-first history and independent favorites`() {
        var history = emptyList<com.example.ymediaplayer.data.OnlineTrackRecord>()
        for (i in 1..115) {
            val scheme = if (i % 2 == 0) "jiosaavn" else "ytmusic"
            val rec = com.example.ymediaplayer.data.OnlineTrackRecord(
                id = i.toLong(),
                uriStr = "$scheme://track_$i",
                title = "Song $i · गाना",
                artist = "Artist $i",
                album = if (scheme == "jiosaavn") "JioSaavn · Album" else "YT Music · Single",
                duration = 210_000L,
                path = "https://example.com/$i",
                artworkUrl = "https://example.com/$i.jpg"
            )
            history = com.example.ymediaplayer.data.OnlineTrackStoreCodec.recordPlayed(history, rec)
        }
        // Capped cleanly at 100 tracks with latest at index 0
        assertEquals(100, history.size)
        assertEquals("ytmusic://track_115", history.first().uriStr)
        assertEquals("jiosaavn://track_16", history.last().uriStr)

        // Playing an older track again promotes it cleanly to index 0 without duplicating
        val repeatTrack = history.last()
        history = com.example.ymediaplayer.data.OnlineTrackStoreCodec.recordPlayed(history, repeatTrack)
        assertEquals(100, history.size)
        assertEquals("jiosaavn://track_16", history.first().uriStr)

        // Local device URI must never enter online history
        val localTrack = com.example.ymediaplayer.data.OnlineTrackRecord(
            id = 999L,
            uriStr = "content://media/external/audio/media/999",
            title = "Local Track",
            artist = "Device",
            album = "Downloads",
            duration = 120_000L,
            path = "/storage/emulated/0/Music/local.mp3",
            artworkUrl = ""
        )
        val unchanged = com.example.ymediaplayer.data.OnlineTrackStoreCodec.recordPlayed(history, localTrack)
        assertEquals(100, unchanged.size)
        assertFalse(unchanged.any { it.uriStr.startsWith("content://") })

        // Encode/decode round-trip preserves Hindi / Unicode titles and metadata
        val encoded = com.example.ymediaplayer.data.OnlineTrackStoreCodec.encode(history)
        val decoded = com.example.ymediaplayer.data.OnlineTrackStoreCodec.decode(encoded)
        assertEquals(100, decoded.size)
        assertEquals(history.first().title, decoded.first().title)

        // Online favorites toggle adds/removes cleanly
        val (favAfterAdd, added) = com.example.ymediaplayer.data.OnlineTrackStoreCodec.toggleFavorite(emptyList(), repeatTrack)
        assertTrue(added)
        assertEquals(1, favAfterAdd.size)
        val (favAfterRemove, removed) = com.example.ymediaplayer.data.OnlineTrackStoreCodec.toggleFavorite(favAfterAdd, repeatTrack)
        assertFalse(removed)
        assertEquals(0, favAfterRemove.size)
    }

    @Test
    fun `YouTube Music view count parser and search sorting place most viewed track first`() {
        assertEquals(1_500_000_000L, YouTubeInnertubeClient.parseViewCount("1.5B views"))
        assertEquals(240_000_000L, YouTubeInnertubeClient.parseViewCount("240M plays"))
        assertEquals(850_000L, YouTubeInnertubeClient.parseViewCount("850K views"))
        assertEquals(12_345L, YouTubeInnertubeClient.parseViewCount("12,345 plays"))
        assertEquals(0L, YouTubeInnertubeClient.parseViewCount("Navin Tripathi"))

        val low = com.example.ymediaplayer.data.MusicItem(1L, mockUri("ytmusic", "a"), "Low Views", "Artist", "YT", 0L, 1000L, 0L, "p1")
        val top = com.example.ymediaplayer.data.MusicItem(2L, mockUri("ytmusic", "b"), "Top Views", "Artist", "YT", 0L, 1000L, 0L, "p2")
        val mid = com.example.ymediaplayer.data.MusicItem(3L, mockUri("ytmusic", "c"), "Mid Views", "Artist", "YT", 0L, 1000L, 0L, "p3")

        val sorted = YouTubeInnertubeClient.sortSongsByViews(
            listOf(
                low to YouTubeInnertubeClient.parseViewCount("450K plays"),
                top to YouTubeInnertubeClient.parseViewCount("320M views"),
                mid to YouTubeInnertubeClient.parseViewCount("18M plays")
            ),
            limit = 10
        )
        assertEquals(listOf("Top Views", "Mid Views", "Low Views"), sorted.map { it.title })

        val saavnPayload = """
            {
              "results": [
                {"id": "1", "title": "Less Plays", "play_count": "15000", "more_info": {"album": "A", "duration": "200"}},
                {"id": "2", "title": "Most Plays", "play_count": "95000000", "more_info": {"album": "B", "duration": "210"}},
                {"id": "3", "title": "Mid Plays", "play_count": 4200000, "more_info": {"album": "C", "duration": "190"}}
              ]
            }
        """.trimIndent()
        val saavnSortedIds = JioSaavnClient.sortIdsByPlayCountFromSearchJson(saavnPayload)
        assertEquals(listOf("2", "3", "1"), saavnSortedIds)
    }
}
