package com.example.ymediaplayer.mycinema

import com.example.ymediaplayer.mycinema.data.CinemaBrowse
import com.example.ymediaplayer.mycinema.data.CinemaMediaFilter
import com.example.ymediaplayer.mycinema.data.CinemaSort
import com.example.ymediaplayer.mycinema.data.TmdbApiClient
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.ConcurrentLinkedQueue

class CinemaBrowseTest {
    private val requests = ConcurrentLinkedQueue<HttpUrl>()

    private fun api(respond: (HttpUrl) -> Pair<Int, String>): TmdbApiClient {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests.add(request.url)
            val (status, json) = respond(request.url)
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(status)
                .message("Test response")
                .body(json.toResponseBody())
                .build()
        }.build()
        return TmdbApiClient("test", client)
    }

    @Test
    fun yearSearchUsesSeparatePremiereFiltersAndIndependentPageCursors() = runBlocking {
        val api = api { url ->
            if (url.encodedPath.endsWith("/movie")) {
                200 to """{"page":1,"total_pages":1,"results":[{"id":1,"release_date":"2010-01-01"}]}"""
            } else if (url.queryParameter("page") == "1") {
                200 to """{"page":1,"total_pages":2,"results":[{"id":1,"first_air_date":"2010-01-02"}]}"""
            } else {
                200 to """{"page":2,"total_pages":2,"results":[{"id":2,"first_air_date":"2010-01-03"}]}"""
            }
        }
        val search = CinemaBrowse(query = "Running Man", year = 2010)
        val first = api.browse(search)
        assertEquals(listOf(false, true), first.items.map { it.isSeries })
        assertEquals(mapOf("tv" to 2), first.nextPages)
        val second = api.browse(search, first.nextPages)
        assertEquals(listOf(2), second.items.map { it.id })
        assertTrue(second.nextPages.isEmpty())
        assertEquals(1, requests.count { it.queryParameter("primary_release_year") == "2010" })
        assertEquals(2, requests.count { it.queryParameter("first_air_date_year") == "2010" })
        assertTrue(requests.all { it.queryParameter("query") == "Running Man" })
    }

    @Test
    fun genreSortAndMediaTypeAreAppliedBeforePagination() = runBlocking {
        val api = api { 200 to """{"page":2,"total_pages":3,"results":[]}""" }
        val genre = CinemaBrowse(genre = "Action", sort = CinemaSort.NEWEST, media = CinemaMediaFilter.TV)
        val page = api.browse(genre, mapOf("tv" to 2))
        val request = requests.single()
        assertEquals("/3/discover/tv", request.encodedPath)
        assertEquals("2", request.queryParameter("page"))
        assertEquals("10759", request.queryParameter("with_genres"))
        assertEquals("first_air_date.desc", request.queryParameter("sort_by"))
        assertEquals(mapOf("tv" to 3), page.nextPages)
    }

    @Test
    fun httpFailureIsDistinctFromAnEmptySuccessfulSearch() = runBlocking {
        val api = api { url ->
            if (url.queryParameter("query") == "offline") 503 to "{}"
            else 200 to """{"page":1,"total_pages":0,"results":[]}"""
        }
        val failure = runCatching { api.browse(CinemaBrowse(query = "offline")) }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertTrue(api.browse(CinemaBrowse(query = "missing")).items.isEmpty())
    }
}
