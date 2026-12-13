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
        assertTrue(OnlineCountry.entries.any { it == OnlineCountry.INDONESIA && it.code == "ID" })
        assertEquals(OnlineCountry.INDIA, OnlineCountry.entries[0])
        assertEquals(OnlineCountry.GLOBAL, OnlineCountry.entries[1])
        assertEquals(OnlineCountry.IRAN, OnlineCountry.entries[2])
        assertEquals(OnlineCountry.INDONESIA, OnlineCountry.entries[3])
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
                {"id": "1", "title": "Hanuman Chalisa Slow", "play_count": "15000", "more_info": []},
                {"id": "2", "title": "Shree Hanuman Chalisa", "play_count": "169103430", "more_info": {"album": "Hanuman", "duration": "589", "artistMap": []}},
                {"id": "3", "title": "Hanuman Bhajan", "play_count": 19644661, "more_info": {"album": "C", "duration": "190"}}
              ]
            }
        """.trimIndent()
        val saavnSortedIds = JioSaavnClient.sortIdsByPlayCountFromSearchJson(saavnPayload)
        assertEquals(listOf("2", "3", "1"), saavnSortedIds)

        val ytFlexCol2RowJson = """
            {
              "playlistItemData": {"videoId": "AETFvQonfV8"},
              "flexColumns": [
                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Shree Hanuman Chalisa"}]}}},
                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Hariharan"}, {"text": " • "}, {"text": "9:41"}]}}},
                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "7.3B plays"}]}}}
              ]
            }
        """.trimIndent()
        assertEquals(7_300_000_000L, YouTubeInnertubeClient.extractResponsiveRowViewCountJson(ytFlexCol2RowJson))
    }

    @Test
    fun `JioSaavn Trending filters out old classics and New Releases sorts newest-first`() {
        val trendingListJson = """
            {
              "list": [
                {"id": "old95", "title": "Classic 95", "year": "1995", "play_count": "220000000", "more_info": {"release_date": "1995-10-20", "duration": "240"}},
                {"id": "new26a", "title": "Fresh Hit 26", "year": "2026", "play_count": "3200000", "more_info": {"release_date": "2026-11-02", "duration": "200"}},
                {"id": "old13", "title": "Old 2013", "year": "2013", "play_count": "370000000", "more_info": {"release_date": "2013-04-04", "duration": "260"}},
                {"id": "new25", "title": "Recent 25", "year": "2025", "play_count": "65000000", "more_info": {"release_date": "2025-12-01", "duration": "210"}}
              ]
            }
        """.trimIndent()
        val filteredTrending = JioSaavnClient.filterTrendingByYearJson(trendingListJson, minYear = 2025)
        assertEquals(listOf("new26a", "new25"), filteredTrending)

        val newReleasesSearchJson = """
            {
              "results": [
                {"id": "oldHuge", "title": "Old Viral", "year": "2016", "play_count": "500000000", "more_info": {"release_date": "2016-05-10", "duration": "220"}},
                {"id": "oct26", "title": "Oct Song", "year": "2026", "play_count": "9000000", "more_info": {"release_date": "2026-10-01", "duration": "195"}},
                {"id": "nov26", "title": "Brand New Nov", "year": "2026", "play_count": "120000", "more_info": {"release_date": "2026-11-27", "duration": "185"}}
              ]
            }
        """.trimIndent()
        val sortedNew = JioSaavnClient.sortNewReleasesNewestFirstJson(newReleasesSearchJson, currentYear = 2026)
        assertEquals(listOf("nov26", "oct26"), sortedNew)
    }

    @Test
    fun `YouTube Music filters out mixes and radios and parses verbose durations`() {
        assertEquals(194_000L, YouTubeInnertubeClient.parseDurationMs("3 min 14 sec"))
        assertEquals(225_000L, YouTubeInnertubeClient.parseDurationMs("3:45"))

        val realSong = com.example.ymediaplayer.data.MusicItem(1L, mockUri("ytmusic", "v1"), "Tu Mil Jaaye", "Arijit Singh", "YT", 0L, 210_000L, 0L, "p1")
        val radioMix = com.example.ymediaplayer.data.MusicItem(2L, mockUri("ytmusic", "v2"), "Top Hits Mix Radio 2026", "Various", "YT", 0L, 240_000L, 0L, "p2")
        val jukebox = com.example.ymediaplayer.data.MusicItem(3L, mockUri("ytmusic", "v3"), "Romantic Audio Jukebox", "Various", "YT", 0L, 1_800_000L, 0L, "p3")

        assertTrue(YouTubeInnertubeClient.isTrackLikeItem(realSong))
        assertFalse(YouTubeInnertubeClient.isTrackLikeItem(radioMix))
        assertFalse(YouTubeInnertubeClient.isTrackLikeItem(jukebox))
    }

    @Test
    fun `SpotifyChartsClient parses Kworb daily HTML, Spotify JSON, Apple RSS, and scores track matches`() {
        val kworbHtml = """
            <tr><td class="text mp"><div><a href="../artist/1.html">Hamza Malik</a> - <a href="../track/a.html">Alfaaz</a> (w/ <a href="../artist/2.html">Zain Zohaib</a>)</div></td><td>1</td></tr>
            <tr><td class="text mp"><div><a href="../artist/3.html">Sai Abhyankkar</a> - <a href="../track/b.html">Veezha Veera (From &quot;O.M: Operation Mole&quot;)</a></div></td><td>2</td></tr>
        """.trimIndent()
        val kworbSeeds = SpotifyChartsClient.parseKworbChartHtml(kworbHtml, 10)
        assertEquals(2, kworbSeeds.size)
        assertEquals(ChartTrackSeed(1, "Alfaaz", "Hamza Malik"), kworbSeeds[0])
        assertEquals(ChartTrackSeed(2, "Veezha Veera (From \"O.M: Operation Mole\")", "Sai Abhyankkar"), kworbSeeds[1])

        val spotifyJson = """
            {
              "chartEntryViewResponses": [
                {
                  "displayChart": {"chartMetadata": {"dimensions": {"chartType": "TOP_TRACK"}}},
                  "entries": [
                    {
                      "chartEntryData": {"currentRank": 1},
                      "trackMetadata": {"trackName": "Last Christmas", "artists": [{"name": "Wham!"}]}
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val spSeeds = SpotifyChartsClient.parseSpotifyPublicGlobalJson(spotifyJson, 10)
        assertEquals(listOf(ChartTrackSeed(1, "Last Christmas", "Wham!")), spSeeds)

        val appleJson = """
            {"feed": {"results": [{"name": "Ashke", "artistName": "Karan Aujla & MXRCI"}]}}
        """.trimIndent()
        val amSeeds = SpotifyChartsClient.parseAppleMusicRssJson(appleJson, 10)
        assertEquals(listOf(ChartTrackSeed(1, "Ashke", "Karan Aujla & MXRCI")), amSeeds)

        val exactScore = SpotifyChartsClient.scoreTrackMatch(
            "Veezha Veera (From \"O.M: Operation Mole\")",
            "Sai Abhyankkar",
            "Veezha Veera",
            "Sai Abhyankkar, Tippu"
        )
        val lofiScore = SpotifyChartsClient.scoreTrackMatch(
            "Veezha Veera",
            "Sai Abhyankkar",
            "Veezha Veera (Slowed + Reverb Lo-Fi)",
            "DJ Random"
        )
        assertTrue(exactScore >= 110)
        assertTrue(exactScore > lofiScore)
    }
}
