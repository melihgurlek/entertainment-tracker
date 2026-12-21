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
    private val source = object : Source {
        override suspend fun search(query: String) = emptyList<SearchResult>()
        override suspend fun details(kind: Kind, sourceId: Int) = Details(
            TitleEntity(source = "tmdb", kind = kind, sourceId = sourceId, isAnime = false, name = "T$count", year = 2020,
                poster = null, ended = false, runtime = null, fetchedAt = 1),
            if (kind == Kind.MOVIE) emptyList() else listOf(SeasonEntity(0, 1, "Season 1")),
            if (kind == Kind.MOVIE) emptyList() else (1..count).map { EpisodeEntity(0, 100 + it, 1, it, "e$it", LocalDate.of(2020, 1, 1)) },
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
}
