package com.melihgurlek.ticket.data

import com.melihgurlek.ticket.core.Kind
import com.melihgurlek.ticket.core.Listing
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * The export file. It carries the episode lists too, so a restore works offline and doesn't depend on
 * TMDB still having the title.
 */
@Serializable
data class Backup(val app: String = APP, val version: Int = VERSION, val exportedOn: String, val titles: List<SavedTitle>) {
    fun encode() = json.encodeToString(serializer(), this)

    companion object {
        /** The app's first name; kept so older files still work. */
        private const val APP = "ticket"
        private const val VERSION = 1
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

        /** Throws [BadBackup] with a reason that can be shown. */
        fun decode(text: String): Backup {
            val head = try {
                json.decodeFromString(Head.serializer(), text)
            } catch (_: SerializationException) {
                throw BadBackup("That file isn't a Stub export.")
            }
            if (head.app != APP) throw BadBackup("That file isn't a Stub export.")
            if (head.version > VERSION) throw BadBackup("That file is from a newer version of the app.")
            return try {
                json.decodeFromString(serializer(), text).also { b -> b.titles.forEach { t -> t.released.day(); t.episodes.forEach { it.airDate.day() } } }
            } catch (_: IllegalArgumentException) {
                throw BadBackup("That file is damaged. Nothing was imported.")
            }
        }
    }
}

class BadBackup(message: String) : Exception(message)

@Serializable
private data class Head(val app: String, val version: Int)

@Serializable
data class SavedTitle(
    val source: String,
    val kind: Kind,
    val sourceId: Int,
    val name: String,
    val year: Int? = null,
    val poster: String? = null,
    val isAnime: Boolean = false,
    val ended: Boolean = false,
    val runtime: Int? = null,
    val fetchedAt: Long = 0,
    val released: String? = null,
    val overview: String? = null,
    val listing: Listing,
    val rating: Int? = null,
    val note: String? = null,
    val addedAt: Long,
    val activeAt: Long,
    val watched: List<SavedWatch> = emptyList(),
    val seasons: List<SavedSeason> = emptyList(),
    val episodes: List<SavedEpisode> = emptyList(),
)

@Serializable
data class SavedWatch(val id: Int, val season: Int, val number: Int, val at: Long)

@Serializable
data class SavedSeason(val number: Int, val name: String)

@Serializable
data class SavedEpisode(val id: Int, val season: Int, val number: Int, val name: String = "", val airDate: String? = null)

fun String?.day(): LocalDate? = this?.let {
    try { LocalDate.parse(it) } catch (e: java.time.DateTimeException) { throw IllegalArgumentException(e) }
}
