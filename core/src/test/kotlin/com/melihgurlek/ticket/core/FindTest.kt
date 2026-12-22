package com.melihgurlek.ticket.core

import org.junit.Assert.*
import org.junit.Test

class FindTest {
    @Test fun `Turkish letters, case, accents and punctuation don't matter`() {
        for (q in listOf("gibi", "gıbı", "GİBİ", "GIBI")) assertEquals(q, 0, matchOf("Gibi", q))
        assertEquals(0, matchOf("Şahsiyet", "sahsi"))
        assertEquals(0, matchOf("Dune: Part Two", "dune part"))
        assertEquals(1, matchOf("Frieren: Beyond Journey's End", "journeys"))
    }

    @Test fun `matches from the start of a word only`() {
        assertEquals(1, matchOf("The Mentalist", "men"))
        assertNull(matchOf("The Mentalist", "list"))
        assertNull(matchOf("The Mentalist", " "))
    }
}
