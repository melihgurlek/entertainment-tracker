package com.melihgurlek.ticket

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.melihgurlek.ticket.core.Kind
import com.melihgurlek.ticket.core.Listing
import com.melihgurlek.ticket.core.Shelf
import com.melihgurlek.ticket.data.*
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class RepositoryTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), Db::class.java)
        .allowMainThreadQueries().build()
    private var count = 1200
    private var firstId = 100
    private val source = object : Source {
        override suspend fun search(query: String) = emptyList<SearchResult>()
        override suspend fun details(kind: Kind, sourceId: Int) = Details(
            TitleEntity(source = "tmdb", kind = kind, sourceId = sourceId, isAnime = false, name = "T$count", year = 2020,
                poster = null, ended = false, runtime = null, fetchedAt = 1, overview = "about"),
            if (kind == Kind.MOVIE) emptyList() else listOf(SeasonEntity(0, 1, "Season 1")),
            if (kind == Kind.MOVIE) emptyList() else (1..count).map { EpisodeEntity(0, firstId + it, 1, it, "e$it", LocalDate.of(2020, 1, 1)) },
        )
    }
    private var clock = 1000L
    private val repo = Repository(db, source) { clock++ }
    private suspend fun item(id: Long) = repo.items(flowOf(LocalDate.of(2026, 1, 1))).first().getValue(id)

    @After fun close() = db.close()

    @Test fun `a refresh keeps watches, rating and note`() = runBlocking {
        val id = repo.open(Kind.SHOW, 7)
        repo.watch(item(id), item(id).progress.regular.take(3))
        db.dao().put(item(id).entry!!.copy(rating = 4, note = "good"))
        count = 1201
        repo.refresh(item(id).title)
        val after = item(id)
        assertEquals("T1201", after.title.name)
        assertEquals(1201, after.progress.outCount)
        assertEquals(3, after.progress.watchedCount)
        assertEquals(4, after.entry!!.rating)
        assertEquals("good", after.entry.note)
    }

    @Test fun `a season TMDB leaves out of a refresh stays`() = runBlocking {
        fun eps(s: Int) = (1..3).map { EpisodeEntity(0, s * 100 + it, s, it, "e", LocalDate.of(2020, 1, 1)) }
        val title = source.details(Kind.SHOW, 9).title
        val both = listOf(SeasonEntity(0, 1, "One"), SeasonEntity(0, 2, "Two"))
        val id = repo.save(Details(title, both, eps(1) + eps(2)))
        repo.watch(item(id), item(id).progress.regular.take(4))
        repo.save(Details(title, both.take(1), eps(1), missing = setOf(2)))
        assertEquals("S2 E2", item(id).progress.run { label(next!!) })
        assertEquals(2, item(id).seasons.size)
        repo.save(Details(title, emptyList(), emptyList()))
        assertEquals(6, item(id).progress.outCount)
        // Really gone, not left out.
        repo.save(Details(title, both.take(1), eps(1)))
        assertEquals(3, item(id).progress.outCount)
    }

    @Test fun `dates only for what was marked one at a time`() = runBlocking {
        val id = repo.open(Kind.SHOW, 7)
        repo.watch(item(id), item(id).progress.regular.take(1)) // Marked while adding: seen before.
        assertNull(item(id).lastWatched)
        repo.watch(item(id), item(id).progress.regular.subList(1, 3)) // Two at once.
        assertTrue(item(id).watchedOn.isEmpty())
        repo.watch(item(id), item(id).progress.regular.subList(3, 4))
        assertEquals(setOf(104), item(id).watchedOn.keys)
        assertEquals(java.time.LocalDate.ofEpochDay(0), item(id).lastWatched)
    }

    @Test fun `a movie comes on its release day`() = runBlocking {
        val base = source.details(Kind.MOVIE, 3)
        fun day(d: LocalDate?) = base.copy(title = base.title.copy(released = d, overview = "x"))
        val id = repo.save(day(LocalDate.of(2026, 1, 2)))
        repo.move(id, Listing.WATCHLIST)
        assertEquals(LocalDate.of(2026, 1, 2), item(id).comes)
        val file = repo.export(LocalDate.of(2026, 1, 1)).encode()
        db.clearAllTables()
        repo.import(Backup.decode(file))
        assertEquals(LocalDate.of(2026, 1, 2), repo.items(flowOf(LocalDate.of(2026, 1, 1))).first().values.single().comes)
        assertNull(repo.items(flowOf(LocalDate.of(2026, 1, 2))).first().values.single().comes)
    }

    @Test fun `undo reverts only that action`() = runBlocking {
        val id = repo.open(Kind.SHOW, 7)
        repo.move(id, Listing.WATCHLIST)
        val undo = repo.watch(item(id), item(id).progress.regular.take(2))
        assertEquals(Shelf.WATCHING, item(id).shelf)
        db.dao().put(item(id).entry!!.copy(rating = 5))
        repo.undo(undo)
        assertEquals(0, item(id).progress.watchedCount)
        assertEquals(Shelf.WATCHLIST, item(id).shelf)
        assertEquals(5, item(id).entry!!.rating)
    }

    @Test fun `marking something new adds it, undo takes it off again`() = runBlocking {
        val id = repo.open(Kind.SHOW, 7)
        assertNull(item(id).shelf)
        val undo = repo.watch(item(id), item(id).progress.regular.take(1))
        assertTrue(item(id).waiting)
        repo.undo(undo)
        assertNull(item(id).shelf)
    }

    @Test fun `a long show can be marked, removed and brought back`() = runBlocking {
        val id = repo.open(Kind.SHOW, 7)
        repo.watch(item(id), item(id).progress.regular)
        assertEquals(1200, item(id).progress.watchedCount)
        val undo = repo.remove(id)
        assertNull(item(id).shelf)
        assertEquals(0, item(id).progress.watchedCount)
        repo.undo(undo)
        assertEquals(1200, item(id).progress.watchedCount)
        assertEquals(Shelf.WATCHING, item(id).shelf)
    }

    @Test fun `movies and shows with the same number stay apart`() = runBlocking {
        val show = repo.open(Kind.SHOW, 7)
        val movie = repo.open(Kind.MOVIE, 7)
        assertNotEquals(show, movie)
        repo.watchMovie(item(movie))
        assertEquals(Shelf.FINISHED, item(movie).shelf)
        repo.unwatchMovie(item(movie))
        assertEquals(Shelf.WATCHLIST, item(movie).shelf)
    }

    @Test fun `clean up only drops what was never added`() = runBlocking {
        clock = 200_000_000L
        val kept = repo.open(Kind.SHOW, 1)
        repo.move(kept, Listing.WATCHLIST)
        val looked = repo.open(Kind.SHOW, 2)
        repo.cleanUp()
        val left = repo.items(flowOf(LocalDate.of(2026, 1, 1))).first()
        assertTrue(kept in left)
        assertFalse(looked in left)
    }

    @Test fun `new episode ids from TMDB don't lose what was watched`() = runBlocking {
        val id = repo.open(Kind.SHOW, 7)
        repo.watch(item(id), item(id).progress.regular.take(3))
        firstId = 90_000
        repo.refresh(item(id).title)
        assertEquals(3, item(id).progress.watchedCount)
        assertEquals(4, item(id).progress.next!!.number)
    }

    @Test fun `export and import bring everything back on an empty phone`() = runBlocking {
        val show = repo.open(Kind.SHOW, 7)
        repo.watch(item(show), item(show).progress.regular.take(700))
        repo.rate(show, 4)
        repo.note(show, "güzel")
        val movie = repo.open(Kind.MOVIE, 7)
        repo.watchMovie(item(movie))
        repo.open(Kind.SHOW, 8) // Only looked at.
        val text = repo.export(LocalDate.of(2026, 1, 1)).encode()

        db.clearAllTables()
        repo.import(Backup.decode(text))
        assertEquals(text, repo.export(LocalDate.of(2026, 1, 1)).encode())
        val back = repo.items(flowOf(LocalDate.of(2026, 1, 1))).first().values
        assertEquals(2, back.size)
        val s = back.first { !it.isMovie }
        assertEquals(701, s.progress.next!!.number)
        assertEquals("güzel", s.entry!!.note)
        assertTrue(back.first { it.isMovie }.movieWatched)
    }

    @Test fun `import adds to what is here and removes nothing`() = runBlocking {
        val id = repo.open(Kind.SHOW, 7)
        repo.watch(item(id), item(id).progress.regular.take(3))
        repo.rate(id, 2)
        repo.note(id, "old")
        val old = repo.export(LocalDate.of(2026, 1, 1))
        repo.unwatch(item(id), item(id).progress.regular.take(1))
        repo.watch(item(id), item(id).progress.regular.subList(3, 5))
        repo.rate(id, 5)
        repo.note(id, null)
        repo.move(id, Listing.DROPPED)
        repo.import(old)
        repo.import(old)
        assertEquals(5, item(id).progress.watchedCount)
        assertEquals(Shelf.DROPPED, item(id).shelf)
        assertEquals(5, item(id).entry!!.rating)
        assertEquals("old", item(id).entry!!.note)
    }

    @Test fun `files that can't be used are refused`() {
        fun why(text: String) = assertThrows(BadBackup::class.java) { Backup.decode(text) }.message!!
        assertTrue("isn't a Ticket export" in why("hello"))
        assertTrue("isn't a Ticket export" in why("""{"titles":[]}"""))
        assertTrue("newer version" in why("""{"app":"ticket","version":2,"things":[]}"""))
        assertTrue("damaged" in why("""{"app":"ticket","version":1,"exportedOn":"x","titles":[{"source":"tmdb"}]}"""))
    }
}
