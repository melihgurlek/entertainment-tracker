package com.melihgurlek.ticket.data

import androidx.room.withTransaction
import com.melihgurlek.ticket.core.Episode
import com.melihgurlek.ticket.core.Kind
import com.melihgurlek.ticket.core.Listing
import com.melihgurlek.ticket.core.Progress
import com.melihgurlek.ticket.core.Shelf
import com.melihgurlek.ticket.core.shelfOf
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

/** One title with everything the screens show about it. */
data class Item(
    val title: TitleEntity,
    val seasons: List<SeasonEntity>,
    val entry: EntryEntity?,
    val progress: Progress,
    val movieWatched: Boolean,
) {
    val id get() = title.id
    val isMovie get() = title.kind == Kind.MOVIE
    val shelf: Shelf? = entry?.let { shelfOf(title.kind, it.listing, progress, movieWatched) }
    /** Has an episode to watch right now. */
    val waiting get() = shelf == Shelf.WATCHING && progress.next != null
}

/** Exactly what one action changed, so undoing it leaves everything else alone. */
data class Undo(val titleId: Long, val added: List<Int>, val removed: List<WatchEntity>, val before: EntryEntity?)

class Repository(private val db: Db, private val source: Source, private val now: () -> Long = System::currentTimeMillis) {
    private val dao = db.dao()

    private val catalogue = combine(dao.titles(), dao.seasons(), dao.episodes()) { titles, seasons, episodes ->
        val s = seasons.sortedBy { it.number }.groupBy { it.titleId }
        val e = episodes.groupBy({ it.titleId }, { Episode(it.episodeId, it.season, it.number, it.name, it.airDate) })
        titles.map { Triple(it, s[it.id].orEmpty(), e[it.id].orEmpty()) }
    }.flowOn(Dispatchers.Default)

    fun items(today: Flow<LocalDate>): Flow<Map<Long, Item>> =
        combine(catalogue, dao.entries(), dao.watches(), today) { titles, entries, watches, day ->
            val e = entries.associateBy { it.titleId }
            val w = watches.groupBy({ it.titleId }, { it.episodeId })
            titles.associate { (t, seasons, episodes) ->
                val seen = w[t.id].orEmpty().toSet()
                t.id to Item(t, seasons, e[t.id], Progress(episodes, seen, day, t.ended), 0 in seen)
            }
        }.flowOn(Dispatchers.Default)

    suspend fun search(query: String) = source.search(query)

    /** Fetches a title so it can be shown. It isn't on any list until the user does something with it. */
    suspend fun open(kind: Kind, sourceId: Int): Long =
        dao.find(Tmdb.SOURCE, kind, sourceId)?.id ?: save(source.details(kind, sourceId))

    suspend fun refresh(t: TitleEntity) { save(source.details(t.kind, t.sourceId)) }

    suspend fun save(d: Details): Long = db.withTransaction {
        val old = dao.find(d.title.source, d.title.kind, d.title.sourceId)
        val id = if (old == null) dao.insert(d.title) else {
            dao.update(d.title.copy(id = old.id, tint = old.tint.takeIf { old.poster == d.title.poster }))
            old.id
        }
        dao.clearSeasons(id)
        dao.clearEpisodes(id)
        dao.putSeasons(d.seasons.map { it.copy(titleId = id) })
        dao.putEpisodes(d.episodes.map { it.copy(titleId = id) })
        id
    }

    suspend fun setTint(id: Long, tint: Int) = dao.setTint(id, tint)

    suspend fun rate(id: Long, rating: Int?) = dao.rate(id, rating)
    suspend fun note(id: Long, note: String?) = dao.note(id, note)

    suspend fun cleanUp() {
        dao.dropUnused(now() - 86_400_000L)
        dao.dropLooseEpisodes()
        dao.dropLooseSeasons()
    }

    suspend fun watch(item: Item, episodes: List<Episode>): Undo {
        val specialsOnly = episodes.isNotEmpty() && episodes.all { it.season == 0 }
        return change(item.id, add = episodes, listing = Listing.WATCHING.takeUnless { specialsOnly && item.entry != null })
    }

    suspend fun unwatch(item: Item, episodes: List<Episode>) = change(item.id, remove = episodes.map { it.id })

    suspend fun watchMovie(item: Item) = change(item.id, add = listOf(MOVIE), listing = Listing.WATCHLIST)

    suspend fun unwatchMovie(item: Item) = change(item.id, remove = listOf(MOVIE.id))

    suspend fun move(id: Long, listing: Listing) = change(id, listing = listing)

    suspend fun remove(id: Long): Undo = db.withTransaction {
        val undo = Undo(id, emptyList(), dao.watchesOf(id), dao.entry(id))
        dao.unwatch(id, undo.removed)
        dao.deleteEntry(id)
        undo
    }

    private suspend fun change(
        id: Long,
        add: List<Episode> = emptyList(),
        remove: List<Int> = emptyList(),
        listing: Listing? = null,
    ): Undo = db.withTransaction {
        val time = now()
        val before = dao.entry(id)
        val had = dao.watchesOf(id).associateBy { it.episodeId }
        val added = add.filter { it.id !in had }
        val removed = remove.mapNotNull { had[it] }
        dao.putWatches(added.map { WatchEntity(id, it.id, it.season, it.number, time) })
        dao.unwatch(id, removed)
        if (listing != null || before == null) {
            val l = listing ?: Listing.WATCHLIST
            dao.put(before?.copy(listing = l, activeAt = time) ?: EntryEntity(id, l, addedAt = time, activeAt = time))
        }
        Undo(id, added.map { it.id }, removed, before)
    }

    suspend fun undo(u: Undo) = db.withTransaction {
        u.added.chunked(500).forEach { dao.unwatch(u.titleId, it) }
        dao.putWatches(u.removed)
        val current = dao.entry(u.titleId)
        when {
            u.before == null -> dao.deleteEntry(u.titleId)
            current == null -> dao.put(u.before)
            else -> dao.put(current.copy(listing = u.before.listing, activeAt = u.before.activeAt))
        }
    }

    // SQLite limits how many values one statement can take.
    @JvmName("unwatchRows")
    private suspend fun TicketDao.unwatch(id: Long, rows: List<WatchEntity>) =
        rows.map { it.episodeId }.chunked(500).forEach { unwatch(id, it) }

    private companion object {
        val MOVIE = Episode(0, 0, 0, "", null)
    }
}
