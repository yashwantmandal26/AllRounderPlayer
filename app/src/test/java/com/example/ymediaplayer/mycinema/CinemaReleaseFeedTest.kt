package com.example.ymediaplayer.mycinema

import com.example.ymediaplayer.mycinema.data.TmdbItem
import com.example.ymediaplayer.mycinema.data.TmdbSearchResponse
import com.example.ymediaplayer.mycinema.data.recentReleases
import com.example.ymediaplayer.mycinema.data.releasedTitles
import com.example.ymediaplayer.mycinema.data.resolveTmdbGenreIds
import com.example.ymediaplayer.mycinema.data.upcomingReleases
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class CinemaReleaseFeedTest {
    private val today = "2026-12-14"

    @Test
    fun recentFeedUsesPremieresAndSortsMoviesAndSeriesTogether() {
        val payload = """
            {"results":[
                {"poster_path":"/cover.jpg","vote_count":20,"id":1,"media_type":"movie","title":"New Film","release_date":"2026-12-13"},
                {"poster_path":"/cover.jpg","vote_count":20,"id":1,"media_type":"tv","name":"New Series","first_air_date":"2026-12-14"},
                {"poster_path":"/cover.jpg","vote_count":20,"id":2,"media_type":"tv","name":"Running Man","first_air_date":"2010-07-11"},
                {"poster_path":"/cover.jpg","vote_count":20,"id":3,"media_type":"movie","title":"Upcoming Film","release_date":"2026-12-15"},
                {"poster_path":"/cover.jpg","vote_count":20,"id":4,"media_type":"movie","title":"Old Film","release_date":"2026-11-14"},
                {"poster_path":"/cover.jpg","vote_count":20,"id":5,"media_type":"tv","name":"At the Cutoff","first_air_date":"2026-11-15"},
                {"poster_path":"/cover.jpg","vote_count":20,"id":1,"media_type":"movie","title":"Duplicate Film","release_date":"2026-12-13"},
                {"poster_path":"/cover.jpg","vote_count":20,"id":6,"media_type":"tv","name":"Undated Series","first_air_date":null},
                {"vote_count":200,"id":7,"media_type":"movie","title":"Missing Poster","release_date":"2026-12-14"},
                {"poster_path":"/cover.jpg","vote_count":2,"id":8,"media_type":"movie","title":"Low Reach","release_date":"2026-12-14"},
                {"poster_path":"/cover.jpg","vote_count":2,"popularity":22.5,"id":9,"media_type":"movie","title":"Popular Regional Premiere","release_date":"2026-12-12"}
            ]}
        """.trimIndent()
        val items = Json.decodeFromString<TmdbSearchResponse>(payload).results

        val recent = items.recentReleases("2026-11-15", today)
        assertEquals(listOf("New Series", "New Film", "Popular Regional Premiere", "At the Cutoff"), recent.map { it.displayName })
        assertEquals(listOf("14 Dec 2026", "13 Dec 2026", "12 Dec 2026", "15 Nov 2026"), recent.map { it.formattedReleaseDate })
    }

    @Test
    fun releasedAndUpcomingDoNotOverlapAndIgnoreInvalidDates() {
        val items = listOf(
            TmdbItem(1, releaseDate = "2026-12-14"),
            TmdbItem(2, releaseDate = "2026-12-15"),
            TmdbItem(3, releaseDate = "2026-11-31"),
            TmdbItem(4, releaseDate = "2027"),
            TmdbItem(5, releaseDate = ""),
            TmdbItem(6, mediaType = "tv", firstAirDate = "2026-12-15"),
            TmdbItem(7, releaseDate = "2026-12-15T00:00:00")
        )

        assertEquals(listOf(1), items.releasedTitles(today).map { it.id })
        assertEquals(listOf(2), items.upcomingReleases(today).map { it.id })
        assertEquals(listOf(1, 2, 6), items.releasedTitles("2026-12-15").map { it.id })
        assertEquals(emptyList<TmdbItem>(), items.upcomingReleases("2026-12-15"))
        assertEquals("2027", items[3].displayYear)
    }

    @Test
    fun genreFiltersUseMatchingVideoGenres() {
        assertEquals(10751 to 10751, resolveTmdbGenreIds("Family"))
        assertEquals(10749 to null, resolveTmdbGenreIds("Romance"))
        assertEquals(27 to null, resolveTmdbGenreIds("Horror"))
        assertEquals(53 to null, resolveTmdbGenreIds("Thrill"))
    }
}
