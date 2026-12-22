package com.melihgurlek.ticket.core

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class DayTest {
    private val today = LocalDate.of(2026, 12, 22) // a Tuesday

    @Test fun `days read the way people say them`() {
        assertEquals("Tomorrow", dayLabel(today.plusDays(1), today))
        assertEquals("Monday", dayLabel(today.plusDays(6), today))
        assertEquals("29 Dec", dayLabel(today.plusDays(7), today))
        assertEquals("12 Jan", dayLabel(LocalDate.of(2027, 1, 12), today))
        assertEquals("Today", pastLabel(today, today))
        assertEquals("Yesterday", pastLabel(today.minusDays(1), today))
        assertEquals("3 Oct", pastLabel(LocalDate.of(2026, 10, 3), today))
        assertEquals("3 Jan 2026", pastLabel(LocalDate.of(2026, 1, 3), today))
        assertEquals("12 Oct 2027", dayLabel(LocalDate.of(2027, 10, 12), today))
    }

    @Test fun `a show returns only when caught up and dated`() {
        fun show(second: LocalDate?, seen: Set<Int>) =
            Progress(listOf(Episode(1, 1, 1, "", today.minusDays(9)), Episode(2, 1, 2, "", second)), seen, today, false).returns
        assertEquals(today.plusDays(3), show(today.plusDays(3), setOf(1)))
        assertNull(show(today.plusDays(3), emptySet()))
        assertNull(show(null, setOf(1)))
    }
}
