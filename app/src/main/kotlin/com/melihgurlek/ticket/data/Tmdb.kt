package com.melihgurlek.ticket.data

import com.melihgurlek.ticket.core.Kind
import java.io.IOException
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

data class SearchResult(val kind: Kind, val sourceId: Int, val name: String, val year: Int?, val poster: String?, val isAnime: Boolean)

/** [missing]: seasons TMDB lists but left out of its answer. That isn't the same as having no episodes. */
data class Details(
    val title: TitleEntity,
    val seasons: List<SeasonEntity>,
    val episodes: List<EpisodeEntity>,
    val missing: Set<Int> = emptySet(),
)

/** TMDB was reached, but couldn't answer. */
class SourceDown(code: Int) : IOException("TMDB answered $code")

/** TMDB no longer has this title. */
class Gone : Exception()

/** What the app needs from a source of titles. */
interface Source {
    suspend fun search(query: String): List<SearchResult>
    suspend fun details(kind: Kind, sourceId: Int): Details
}

class Tmdb(private val http: OkHttpClient, private val key: String) : Source {

    override suspend fun search(query: String): List<SearchResult> {
        val found = searchOnce(query)
        // TMDB doesn't treat ı and i as the same letter, but Turkish keyboards mix them up.
        return if (found.isEmpty() && 'ı' in query) searchOnce(query.replace('ı', 'i')) else found
    }

    private suspend fun searchOnce(query: String) =
        get("search/multi", "query" to query, "language" to "en-US").list("results").mapNotNull { r ->
            val kind = when (r.str("media_type")) {
                "movie" -> Kind.MOVIE
                "tv" -> Kind.SHOW
                else -> return@mapNotNull null
            }
            SearchResult(kind, r.int("id") ?: return@mapNotNull null, r.name(), r.year(), r.str("poster_path"), r.anime())
        }

    override suspend fun details(kind: Kind, sourceId: Int): Details {
        val path = if (kind == Kind.MOVIE) "movie/$sourceId" else "tv/$sourceId"
        val english = get(path, "language" to "en-US")
        val language = if (english.str("original_language") == "tr") "tr-TR" else "en-US"
        val main = if (language == "en-US") english else get(path, "language" to language)
        val title = TitleEntity(
            source = SOURCE,
            kind = kind,
            sourceId = sourceId,
            isAnime = english.anime(),
            name = english.name(),
            year = main.year(),
            poster = main.str("poster_path") ?: english.str("poster_path"),
            ended = main.str("status") in setOf("Ended", "Canceled"),
            runtime = main.int("runtime")?.takeIf { it > 0 },
            fetchedAt = System.currentTimeMillis(),
            released = main.date("first_air_date") ?: main.date("release_date"),
            overview = main.str("overview") ?: english.str("overview"),
        )
        if (kind == Kind.MOVIE) return Details(title, emptyList(), emptyList())

        val seasons = main.list("seasons").mapNotNull { s ->
            SeasonEntity(0, s.int("season_number") ?: return@mapNotNull null, s.str("name").orEmpty())
        }
        val missing = mutableSetOf<Int>()
        // One request carries up to 20 seasons.
        val episodes = seasons.chunked(20).flatMap { part ->
            val body = get(path, "language" to language, "append_to_response" to part.joinToString(",") { "season/${it.number}" })
            part.flatMap { s ->
                val season = body["season/${s.number}"] as? JsonObject
                if (season?.get("episodes") !is JsonArray) missing += s.number
                season?.list("episodes").orEmpty()
            }
        }.mapNotNull { e ->
            EpisodeEntity(
                titleId = 0,
                episodeId = e.int("id") ?: return@mapNotNull null,
                season = e.int("season_number") ?: return@mapNotNull null,
                number = e.int("episode_number") ?: return@mapNotNull null,
                name = e.str("name").orEmpty(),
                airDate = e.date("air_date"),
            )
        }
        val used = episodes.map { it.season }.toSet()
        return Details(title, seasons.filter { it.number in used }, episodes, missing)
    }

    private suspend fun get(path: String, vararg query: Pair<String, String>): JsonObject = runInterruptible(Dispatchers.IO) {
        val url = "https://api.themoviedb.org/3/$path".toHttpUrl().newBuilder()
        query.forEach { (k, v) -> url.addQueryParameter(k, v) }
        val request = Request.Builder()
        // The long token goes in a header, the short key in the address.
        if (key.length > 40) request.header("Authorization", "Bearer $key") else url.addQueryParameter("api_key", key)
        http.newCall(request.url(url.build()).build()).execute().use { r ->
            if (r.code == 404) throw Gone()
            if (!r.isSuccessful) throw SourceDown(r.code)
            Json.parseToJsonElement(r.body.string()).jsonObject
        }
    }

    companion object {
        const val SOURCE = "tmdb"
        fun poster(path: String, width: Int) = "https://image.tmdb.org/t/p/w$width$path"
    }
}

private fun JsonObject.str(k: String) = (get(k) as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
private fun JsonObject.int(k: String) = (get(k) as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull
private fun JsonObject.list(k: String) = (get(k) as? JsonArray).orEmpty().map { it.jsonObject }
private fun JsonObject.date(k: String) = str(k)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
private fun JsonObject.year() = (date("first_air_date") ?: date("release_date"))?.year

/** Turkish titles keep their own name: "Gibi", not "As If". */
private fun JsonObject.name(): String {
    val original = str("original_name") ?: str("original_title")
    val english = str("name") ?: str("title")
    return (if (str("original_language") == "tr") original ?: english else english ?: original).orEmpty()
}

private fun JsonObject.anime(): Boolean {
    val animation = (get("genre_ids") as? JsonArray)?.any { it.jsonPrimitive.intOrNull == 16 } == true ||
        list16("genres")
    return animation && str("original_language")?.lowercase(Locale.ROOT) == "ja"
}

private fun JsonObject.list16(k: String) = (get(k) as? JsonArray).orEmpty().any { (it as? JsonObject)?.int("id") == 16 }
