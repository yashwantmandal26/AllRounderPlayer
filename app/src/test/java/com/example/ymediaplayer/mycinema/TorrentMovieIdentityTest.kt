package com.example.ymediaplayer.mycinema

import com.example.ymediaplayer.mycinema.data.TmdbItem
import com.example.ymediaplayer.mycinema.data.matchesTorrentMovie
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TorrentMovieIdentityTest {
    @Test fun rejectsSleepingBeautyInsideABugsLifeSource() {
        val movie = TmdbItem(id = 1, title = "A Bug’s Life", releaseDate = "1998-11-25")
        assertTrue(movie.matchesTorrentMovie("A.Bugs.Life.1998.1080p.BluRay.mp4"))
        assertFalse(movie.matchesTorrentMovie("A Bugs Life Collection/Sleeping.Beauty.1959.mkv"))
    }

    @Test fun distinguishesSequelsAndRemakesByTitleAndYear() {
        val movie = TmdbItem(id = 1, title = "Cars", releaseDate = "2006")
        assertTrue(movie.matchesTorrentMovie("Cars 2006 1080p BluRay"))
        assertFalse(movie.matchesTorrentMovie("Cars.3.2017.1080p.mp4"))
        val remake = TmdbItem(id = 2, title = "Dune", releaseDate = "2021")
        assertTrue(remake.matchesTorrentMovie("Dune 2021 Hindi 1080p"))
        assertFalse(remake.matchesTorrentMovie("Dune Hindi 1984 1080p"))
    }

    @Test fun acceptsAlternatelyTitledReleasesUsingOriginalMovieTitle() {
        val movie = TmdbItem(id = 1, title = "Amelie", originalTitle = "Le Fabuleux Destin d’Amélie Poulain")
        assertTrue(movie.matchesTorrentMovie("[Release] Le.Fabuleux.Destin.dAmélie.Poulain.2001.mkv"))
    }
}
