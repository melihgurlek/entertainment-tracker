package com.melihgurlek.ticket.data

import androidx.room.withTransaction
import com.melihgurlek.ticket.core.Episode
import com.melihgurlek.ticket.core.Kind
import com.melihgurlek.ticket.core.Listing
import com.melihgurlek.ticket.core.Progress
import com.melihgurlek.ticket.core.Shelf
import com.melihgurlek.ticket.core.shelfOf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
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
    private val watches: List<WatchEntity> = emptyList(),
) {
    val id get() = title.id
    val isMovie get() = title.kind == Kind.MOVIE
    val shelf: Shelf? = entry?.let { shelfOf(title.kind, it.listing, progress, movieWatched) }
    /** Has an episode to watch right now. */
    val waiting get() = shelf == Shelf.WATCHING && progress.next != null
    /** The day there will be something to watch, when there isn't yet. */
    val comes: LocalDate? get() {
        val premiere = title.released?.takeIf { it > progress.today }
        return if (isMovie) premiere.takeUnless { movieWatched } else progress.returns ?: premiere.takeIf { progress.outCount == 0 }
    }

    /**
     * When each episode was watched, or a movie under id 0. Only for marks made one at a time on a title that
     * was already here: the rest is catching up on what was seen long before, and today's date would be false.
     */
    val watchedOn: Map<Int, LocalDate> by lazy {
        val zone = ZoneId.systemDefault()
        watches.groupBy { it.watchedAt }.filter { (at, group) -> group.size == 1 && at != entry?.addedAt }
            .map { (at, group) -> group[0].episodeId to Instant.ofEpochMilli(at).atZone(zone).toLocalDate() }.toMap()
    }

    /** Null when the latest mark was catching up. */
    val lastWatched: LocalDate? get() = watches.maxByOrNull { it.watchedAt }?.let { watchedOn[it.episodeId] }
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
            val w = watches.groupBy { it.titleId }
            titles.associate { (t, seasons, episodes) ->
                val marks = w[t.id].orEmpty()
                val seen = marks.map { it.episodeId }.toSet()
                t.id to Item(t, seasons, e[t.id], Progress(episodes, seen, day, t.ended), 0 in seen, marks)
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
        // What TMDB left out stays as it was; an answer without any episodes is a gap too.
        val gap = { season: Int -> season in d.missing || d.episodes.isEmpty() }
        val keptSeasons = dao.seasonsOf(id).filter { gap(it.number) }
        val keptEpisodes = dao.episodesOf(id).filter { gap(it.season) }
        dao.clearSeasons(id)
        dao.clearEpisodes(id)
        dao.putSeasons(keptSeasons)
        dao.putEpisodes(keptEpisodes)
        dao.putSeasons(d.seasons.map { it.copy(titleId = id) })
        dao.putEpisodes(d.episodes.map { it.copy(titleId = id) })
        relink(id)
        id
    }

    /** Points watches at the right episodes again when TMDB has given them new ids. */
    private suspend fun relink(id: Long) {
        val episodes = dao.episodesOf(id)
        val known = episodes.map { it.episodeId }.toSet()
        val lost = dao.watchesOf(id).filter { it.episodeId != MOVIE.id && it.episodeId !in known }
        if (lost.isEmpty()) return
        val byPlace = episodes.associateBy { it.season to it.number }
        val seen = dao.watchesOf(id).map { it.episodeId }.toSet()
        val moved = lost.mapNotNull { w -> byPlace[w.season to w.number]?.let { w to it.episodeId } }
        dao.unwatch(id, moved.map { it.first })
        dao.putWatches(moved.filter { it.second !in seen }.map { (w, to) -> w.copy(episodeId = to) })
    }

    suspend fun export(day: LocalDate): Backup = db.withTransaction {
        Backup(exportedOn = day.toString(), titles = dao.listed().map { t ->
            val e = dao.entry(t.id)!!
            SavedTitle(
                t.source, t.kind, t.sourceId, t.name, t.year, t.poster, t.isAnime, t.ended, t.runtime, t.fetchedAt,
                t.released?.toString(), t.overview,
                e.listing, e.rating, e.note, e.addedAt, e.activeAt,
                dao.watchesOf(t.id).map { SavedWatch(it.episodeId, it.season, it.number, it.watchedAt) },
                dao.seasonsOf(t.id).map { SavedSeason(it.number, it.name) },
                dao.episodesOf(t.id).map { SavedEpisode(it.episodeId, it.season, it.number, it.name, it.airDate?.toString()) },
            )
        })
    }

    /**
     * Adds what the file has to what is here, all or nothing. Never removes anything: watched episodes add
     * up, and where both have a title, the one used last decides its list, rating and note.
     */
    suspend fun import(b: Backup) = db.withTransaction {
        b.titles.forEach { s ->
            val id = dao.find(s.source, s.kind, s.sourceId)?.id ?: dao.insert(TitleEntity(
                source = s.source, kind = s.kind, sourceId = s.sourceId, isAnime = s.isAnime, name = s.name, year = s.year,
                poster = s.poster, ended = s.ended, runtime = s.runtime,
                // A file from before these were saved: fetch them.
                fetchedAt = if (s.released == null && s.overview == null) 0 else s.fetchedAt,
                released = s.released.day(), overview = s.overview,
            )).also { new ->
                dao.putSeasons(s.seasons.map { SeasonEntity(new, it.number, it.name) })
                dao.putEpisodes(s.episodes.map { EpisodeEntity(new, it.id, it.season, it.number, it.name, it.airDate.day()) })
            }
            val had = dao.watchesOf(id).map { it.episodeId }.toSet()
            dao.putWatches(s.watched.filter { it.id !in had }.map { WatchEntity(id, it.id, it.season, it.number, it.at) })
            relink(id)
            val saved = EntryEntity(id, s.listing, s.rating, s.note, s.addedAt, s.activeAt)
            val here = dao.entry(id)
            val (used, other) = if (here == null || saved.activeAt > here.activeAt) saved to here else here to saved
            dao.put(used.copy(
                rating = used.rating ?: other?.rating,
                note = used.note ?: other?.note,
                addedAt = minOf(used.addedAt, other?.addedAt ?: used.addedAt),
            ))
        }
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
