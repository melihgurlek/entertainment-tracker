package com.melihgurlek.ticket.core

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class ProgressTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val old = LocalDate.of(2020, 1, 1)

    private fun season(n: Int, numbers: IntRange, date: LocalDate? = old) =
        numbers.map { Episode(n * 10_000 + it, n, it, "e$it", date) }

    private fun progress(eps: List<Episode>, watched: Int = 0, ended: Boolean = false) =
        Progress(eps, eps.filter { it.season > 0 }.take(watched).map { it.id }.toSet(), today, ended)

    @Test fun `next crosses into the following season`() {
        val p = progress(season(1, 1..3) + season(2, 1..3), 3)
        assertEquals("S2 E1", p.label(p.next!!))
    }

    @Test fun `single season says Episode`() {
        val p = progress(season(1, 1..38), 28)
        assertEquals("Episode 29", p.label(p.next!!))
    }

    @Test fun `continuous numbering says Episode and shows the range`() {
        val p = progress(season(1, 1..61) + season(2, 62..77), 61)
        assertEquals("Episode 62", p.label(p.next!!))
        assertEquals("Whiskey Peak, 62 to 77", p.seasonLabel(2, "Whiskey Peak"))
        assertEquals("62 to 77", p.seasonTab(2))
        assertEquals("Season 2", progress(season(1, 1..3) + season(2, 1..3)).seasonTab(2))
    }

    @Test fun `specials never count or come next`() {
        val sp = season(0, 1..4, null)
        val p = Progress(sp + season(1, 1..2), setOf(sp[0].id), today, false)
        assertEquals(0, p.watchedCount)
        assertEquals(1, p.next!!.season)
        assertEquals("Special 1", p.label(sp[0]))
        assertEquals(listOf(sp[3]), p.upTo(sp[3]))
    }

    @Test fun `unaired and undated episodes are not next`() {
        assertNull(progress(season(1, 1..2) + season(2, 1..1, today.plusDays(1)), 2).next)
        assertNull(progress(season(1, 1..2) + season(2, 1..1, null), 2).next)
        assertNotNull(progress(season(1, 1..2) + season(2, 1..1, today), 2).next)
    }

    @Test fun `caught up is finished only when the show ended`() {
        assertTrue(progress(season(1, 1..2), 2, ended = true).finished)
        assertFalse(progress(season(1, 1..2), 2, ended = false).finished)
        assertFalse(progress(season(1, 1..2) + season(2, 1..1, today.plusDays(9)), 2, ended = true).finished)
    }

    @Test fun `a gap doesn't pull the show back, and marking forward leaves it alone`() {
        val eps = season(1, 1..10)
        val p = Progress(eps, eps.take(5).map { it.id }.toSet() - eps[1].id, today, false)
        assertEquals(6, p.next!!.number)
        assertEquals(listOf(6, 7, 8), p.upTo(eps[7]).map { it.number })
        assertEquals(listOf(eps[1]), p.upTo(eps[1]))
    }

    @Test fun `going back takes the episode and everything after it`() {
        val eps = season(1, 1..10)
        assertEquals(listOf(4, 5, 6), progress(eps, 6).from(eps[3]).map { it.number })
    }

    @Test fun `last is the furthest watched, not a special or a season to come`() {
        val eps = season(0, 1..2, null) + season(1, 1..3) + season(2, 1..3, today.plusDays(9))
        assertEquals(null, progress(eps).last)
        val p = Progress(eps, eps.filter { it.season < 2 }.map { it.id }.toSet(), today, false)
        assertEquals(1 to 3, p.last!!.let { it.season to it.number })
        assertEquals(null, p.next)
    }

    @Test fun `shelves`() {
        val done = progress(season(1, 1..2), 2, ended = true)
        val none = progress(emptyList())
        assertEquals(Shelf.FINISHED, shelfOf(Kind.SHOW, Listing.WATCHING, done, false))
        assertEquals(Shelf.DROPPED, shelfOf(Kind.SHOW, Listing.DROPPED, done, false))
        assertEquals(Shelf.WATCHLIST, shelfOf(Kind.MOVIE, Listing.WATCHLIST, none, false))
        assertEquals(Shelf.FINISHED, shelfOf(Kind.MOVIE, Listing.WATCHLIST, none, true))
    }

    @Test fun `a new episode moves a show forward, a backlog doesn't`() {
        val fresh = Episode(1, 1, 5, "", today)
        val backlog = Episode(2, 1, 5, "", old)
        val yesterday = today.minusDays(1).atTime(20, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val lastWeek = yesterday - 6 * 86_400_000L
        assertTrue(continueKey(lastWeek, fresh, ZoneOffset.UTC) > continueKey(yesterday, backlog, ZoneOffset.UTC))
        assertEquals(lastWeek, continueKey(lastWeek, backlog, ZoneOffset.UTC))
    }

    @Test fun `tint finds the hue and survives packing`() {
        val t = Tint.of(IntArray(50) { if (it < 40) 0xFF2266CC.toInt() else 0xFFFFFFFF.toInt() })
        assertEquals(216f, t.hue, 2f)
        assertTrue(t.saturation <= .27f)
        assertEquals(t.hue, Tint.unpack(t.pack()).hue, 1f)
        assertEquals(.08f, Tint.of(IntArray(9) { 0xFF888888.toInt() }).saturation, .001f)
    }
}
