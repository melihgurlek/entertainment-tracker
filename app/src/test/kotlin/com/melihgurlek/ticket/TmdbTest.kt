package com.melihgurlek.ticket

import com.melihgurlek.ticket.core.Kind
import com.melihgurlek.ticket.data.Tmdb
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class TmdbTest {
    private fun tmdb(body: String) = Tmdb(OkHttpClient.Builder().addInterceptor { chain ->
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(body.toResponseBody()).build()
    }.build(), "key")

    @Test fun `a season left out isn't mistaken for an empty one`() = runBlocking {
        val d = tmdb("""{"name":"Show","original_language":"en","status":"Ended",
            "seasons":[{"season_number":1,"name":"One"},{"season_number":2,"name":"Two"},{"season_number":3,"name":"Three"}],
            "season/1":{"episodes":[{"id":11,"season_number":1,"episode_number":1,"name":"Pilot","air_date":"2020-01-01"}]},
            "season/2":{"episodes":[]}}""").details(Kind.SHOW, 1)
        assertEquals(listOf(11), d.episodes.map { it.episodeId })
        assertEquals(setOf(3), d.missing)
    }
}
